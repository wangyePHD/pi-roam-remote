import assert from "node:assert/strict";
import { it } from "node:test";
import { BACKGROUND_CONTEXT as ctx } from "@earendil-works/pi-roam/v1";
import type { ServerCommand } from "@earendil-works/pi-roam/v1/server";
import { issueQuickPair } from "../quick-pair.ts";

it("opens only this Pi's Radius sign-in route, without exporting account details", async () => {
	const commands = new Map<string, ServerCommand>();
	const issue = () => issueQuickPair(commands, ctx);
	assert.equal((await issue()).code, "");
	const url = "https://studio.example.test/open?code=fixture%2B1#route=test";
	let state = "offline",
		value = url,
		calls = 0;
	commands.set("radius-status", {
		name: "radius-status",
		run: async () => ({
			server: "studio",
			name: "Mac 书房",
			remote: { status: { status: state } },
			signedIn: { user: "private" },
		}),
	});
	commands.set("radius-open", {
		name: "radius-open",
		run: async (_, args) => {
			calls++;
			assert.deepEqual(args, { server: "studio", path: "/_pi-roam/sign-in/radius/" });
			return { kind: "grant", url: value };
		},
	});
	assert.equal((await issue()).code, "");
	assert.equal(calls, 0);
	state = "online";
	assert.equal((await issue()).code, `pi-remote:open:Mac%20%E4%B9%A6%E6%88%BF\n${url}`);
	for (value of ["http://studio.example.test/", "https://user@studio.example.test/", "invalid"])
		assert.equal((await issue()).code, "");
	for (const kind of ["notEnabled", "notFound", "signedOut"]) {
		commands.set("radius-open", { name: "radius-open", run: async () => ({ kind }) });
		assert.equal((await issue()).code, "");
	}
});
