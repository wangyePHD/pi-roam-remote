import assert from "node:assert/strict";
import { it } from "node:test";
import {
	type Ctx,
	BACKGROUND_CONTEXT as ctx,
	INVITE_PATH,
	InviteLinks,
	idOf,
	Me,
	PI_WORKSPACE,
	type PiRoamPrincipal,
	RolePlaces,
	type SessionId,
	sessionOf,
	ThingsList,
	until,
	uuidv7,
	Workspace,
	type WorkspaceId,
	withTicks,
} from "@earendil-works/pi-roam/v1";
import { inputAuthor, saidParts } from "@earendil-works/pi-roam/v1/harness";
import { makeWorkspace, Things } from "@earendil-works/pi-roam/v1/server";
import { AgentConversation, AgentKind, SessionWorkspace } from "@earendil-works/pi-roam/v1/sessions";
import {
	callAnswer,
	ids,
	owner,
	person,
	TEST_MODEL_PROVIDER,
	testModelProvider,
	testServer,
	within,
} from "@earendil-works/pi-roam/v1/testing";
import type { ConversationView, EntryRecord } from "@earendil-works/pi-roam/v1/web";

type ClientContext = Ctx<PiRoamPrincipal>;

async function mainAgent(c: ClientContext, session: SessionId) {
	const things = await c.get(ThingsList, { workspace: session, kind: AgentKind.name, from: "" });
	const [row] = (await until(things.list, (list) => list.rows.length > 0, within("session agent", c))).rows;
	const agent = await c.get(AgentKind.contract, { workspace: session, thing: idOf(AgentKind, row!)! });
	const conversation = await until(agent.main, (key) => key !== null, within("main conversation", c));
	assert.ok(conversation);
	const feed = await c.get(AgentConversation, { session, conversation });
	const controls = withTicks(feed, "read", "send", "stop");
	assert.ok(controls);
	return {
		conversation,
		send: (text: string, whenBusy: "steer" | "followUp" = "steer") =>
			controls.submit({ parts: [text], requestId: uuidv7(), whenBusy }, c),
		stop: () => controls.abort(c),
		returned: controls.returned,
		async historyAfter(count: number) {
			await until(
				controls.view,
				(value) => {
					const view = value as ConversationView | null;
					return view?.entries.filter((e) => e.kind === "pi.assistant").length === count;
				},
				within(`assistant turn ${count}`, c),
			);
			const { items } = await controls.entries({ limit: 20, order: "ascending" }, c);
			return (items as EntryRecord[]).flatMap((entry) => {
				const author = inputAuthor(entry);
				const message = entry.model?.[0];
				if (author?.kind !== "person" || message?.role !== "user" || typeof message.content === "string") return [];
				const text = saidParts(message.content, entry)
					.map((part) => (part.type === "text" ? part.text : ""))
					.join("");
				return [{ person: author.person, text }];
			});
		},
	};
}

it(
	"one-use session and Pi invites: two people control one agent without sharing private sessions",
	{ timeout: 60000 },
	async (t) => {
		const server = await testServer({ plugins: [TEST_MODEL_PROVIDER] }, ctx);
		t.after(() => server.close(ctx));
		const host = await owner(server, ctx);
		const guest = await person(server, { name: "Guest" }, ctx);
		const desk = await server.client(host, ctx);
		const phone = await server.client(guest, ctx);
		const pi = await server.host.root(async (c) => (await c.get(Things, {})).pi({}, c), ctx);
		// The last turn stays busy in the test server's scratch folder until the guest stops it.
		const provider = await testModelProvider(
			server,
			{
				workspace: pi,
				by: host,
				script: ["First reply", "Second reply", callAnswer("bash", { command: "sleep 30" })],
			},
			ctx,
		);
		const model = { provider, model: ids.model("faux-1"), thinking: "off" } as const;
		const session = (name: string, shared: boolean) =>
			server.host.root(async (c) => {
				const { workspace } = await makeWorkspace(
					await c.get(Things, {}),
					SessionWorkspace,
					{
						workspace: pi,
						name,
						input: { shared, model, location: null },
						by: { kind: "person", person: host.person },
					},
					c,
				);
				return sessionOf(workspace);
			}, ctx);
		const shared = await session("Collaboration", true);
		const sibling = await session("Other session", true);
		const privateSession = await session("Private", false);

		const origin = `http://127.0.0.1:${server.port}`;
		const authorization = `Bearer ${server.token(guest)}`;
		async function invite(workspace: WorkspaceId, role: "participant" | "editor" = "participant") {
			const expires = 10 * 60 * 1000;
			const target = workspace === PI_WORKSPACE ? pi : workspace;
			const url = await desk.root(async (c) => {
				const share = withTicks(await c.get(Workspace, { workspace }), "share");
				assert.ok(share);
				const start = Date.now();
				const link = await share.invite({ role, uses: 1, expires }, c);
				const links = await c.get(InviteLinks, { workspace: target });
				const { rows } = await until(
					links.list,
					(list) => list.rows.some((r) => r.invite === link.invite),
					within("open invite", c),
				);
				const row = rows.find((r) => r.invite === link.invite)!;
				assert.equal(row.role, role);
				assert.equal(row.uses, 1);
				assert.ok(row.expiresAt >= start + expires && row.expiresAt <= Date.now() + expires);
				return new URL(link.url, origin);
			}, ctx);
			assert.equal(url.origin, origin);
			assert.equal(url.pathname, INVITE_PATH);
			assert.ok(url.hash.length > 1);
			const redeem = () =>
				fetch(`${origin}${INVITE_PATH}`, {
					method: "POST",
					headers: { origin, authorization, "content-type": "application/json" },
					body: JSON.stringify({ token: url.hash.slice(1) }),
					redirect: "error",
				});
			const joined = await redeem();
			assert.equal(joined.status, 200);
			const { open } = (await joined.json()) as { open: string };
			assert.equal(open.split("/").at(-1), target);
			assert.equal((await redeem()).status, 403);
		}

		async function checkAccess(scope: "session" | "pi") {
			const visible = scope === "pi" ? [shared, sibling] : [shared];
			const hidden = scope === "pi" ? [privateSession] : [sibling, privateSession];
			await phone.root(async (c) => {
				const me = (await c.get(Me, {})).me.value;
				assert.ok(me.kind === "person" && me.person === guest.person && !me.owner);
				const root = await c.get(Workspace, { workspace: PI_WORKSPACE });
				assert.equal(root.info.value.present, scope === "pi");
				assert.equal(withTicks(root, "share"), undefined);
				const places = await c.get(RolePlaces, {
					under: root.info.value.workspace,
					kind: "",
					containers: false,
					makes: "",
					activity: false,
				});
				const { rows } = await until(
					places.list,
					(list) => list.rows.some((row) => row.workspace === visible.at(-1)),
					within("guest role list", c),
				);
				const sessions = rows.filter((row) => row.kind === SessionWorkspace.name);
				assert.deepEqual(new Set(sessions.map((row) => row.workspace)), new Set(visible));
				for (const row of sessions) assert.equal(row.role, "participant");
				assert.equal(rows.find((row) => row.workspace === pi)?.role, scope === "pi" ? "participant" : undefined);
				for (const workspace of hidden) {
					await assert.rejects(c.get(Workspace, { workspace }), { code: "forbidden" });
				}
			}, ctx);
		}

		await invite(shared);
		await checkAccess("session");
		await desk.root(
			async (a) =>
				phone.root(async (b) => {
					const first = await mainAgent(a, shared);
					const second = await mainAgent(b, shared);
					assert.equal(first.conversation, second.conversation);
					const one = { person: host.person, text: "From owner" };
					const two = { person: guest.person, text: "From guest" };
					await first.send(one.text);
					assert.deepEqual(await second.historyAfter(1), [one]);
					await second.send(two.text);
					assert.deepEqual(await first.historyAfter(2), [one, two]);
					await first.send("Keep working");
					await second.historyAfter(3);
					await first.send("Next task", "followUp");
					await second.stop();
					const returned = await until(
						first.returned,
						(items) => items.length > 0,
						within("owner's queued message after guest stop", a),
					);
					assert.deepEqual(
						returned.map((item) => item.said),
						["Next task"],
					);
				}, ctx),
			ctx,
		);

		await invite(PI_WORKSPACE);
		await checkAccess("pi");
		const revokePi = () =>
			desk.root(async (c) => {
				const admin = withTicks(await c.get(Workspace, { workspace: PI_WORKSPACE }), "share");
				assert.ok(admin);
				await admin.unsetRole({ party: { kind: "person", person: guest.person } }, c);
			}, ctx);
		await revokePi();
		// Removing a broad grant must leave the independent session grant in place.
		await checkAccess("session");
		await invite(PI_WORKSPACE, "editor");
		await phone.root(async (c) => {
			const root = await c.get(Workspace, { workspace: PI_WORKSPACE });
			assert.equal(withTicks(root, "share"), undefined);
			const make = withTicks(root, "make");
			assert.ok(make);
			const created = await make.makeWorkspace(
				{ kind: SessionWorkspace.name, name: "New from phone", input: { model, location: null } },
				c,
			);
			assert.ok(created.workspace);
			await assert.rejects(c.get(Workspace, { workspace: privateSession }), { code: "forbidden" });
		}, ctx);
	},
);
