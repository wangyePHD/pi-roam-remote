import assert from "node:assert/strict";
import { mkdtemp, readdir, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { it } from "node:test";
import { BACKGROUND_CONTEXT as ctx, SIGN_IN_STORAGE } from "@earendil-works/pi-roam/v1";
import { CodingApp } from "@earendil-works/pi-roam/v1/coding";
import { SignIns } from "@earendil-works/pi-roam/v1/server/sign-in";
import { BROWSER_SKIP, Browser, DESKTOP, owner, PHONE, person, testServer } from "@earendil-works/pi-roam/v1/testing";
import { RemoteApp } from "../contract.ts";

it(
	"desktop pairing, shared grant, compact display and account isolation",
	{ skip: BROWSER_SKIP, timeout: 45000 },
	async (t) => {
		const fixture = await mkdtemp(join(tmpdir(), "remote-ui-"));
		t.after(() => rm(fixture, { recursive: true, force: true }));
		// Only the disposable Pi supplies a simulated Radius grant.
		for (const name of await readdir(".")) {
			if (!name.match(/\.(tsx?|css)$/) && name !== "plugin.json") continue;
			let content = await readFile(name, "utf8");
			if (name === "quick-pair.ts")
				content =
					'export async function issueQuickPair(){return {code:"pi-remote:open:Demo"+String.fromCharCode(10)+"https://demo.example.test/launch?code="+Date.now()+"a".repeat(800), message:""}}';
			await writeFile(join(fixture, name), content);
		}
		const host = await testServer({ plugins: [fixture] }, ctx);
		const address = `http://127.0.0.1:${host.port}`;
		const main = await owner(host, ctx);
		const visitor = await person(host, { name: "Visitor" }, ctx);
		const pages: Browser[] = [];
		t.after(async () => {
			for (const page of pages) await page.close();
			await host.close(ctx);
		});
		async function session(account: typeof main, desktop: boolean) {
			const tab = await Browser.start();
			pages.push(tab);
			const { token } = await host.host.root(
				async (c) =>
					(await c.get(SignIns, {})).issue(
						{
							kind: "browser",
							person: account.person,
							subject: account.person,
							name: account.name,
							provider: "test",
							label: desktop ? "Desktop" : "Mobile",
						},
						c,
					),
				ctx,
			);
			await tab.size(desktop ? DESKTOP : PHONE);
			await tab.open(`${address}/_pi-roam/signed-in`);
			await tab.evaluate(`localStorage.setItem(${JSON.stringify(SIGN_IN_STORAGE)},${JSON.stringify(token)})`);
			await tab.open(`${address}/?app=${desktop ? CodingApp : RemoteApp}`);
			return tab;
		}
		const desk = await session(main, true);
		await desk.wait('!!document.querySelector("[data-coding-rail-collapse] + span [data-pi-remote]")');
		const icon = await desk.box("[data-pi-remote]");
		await desk.call("Input.dispatchMouseEvent", {
			type: "mouseMoved",
			x: icon.x + icon.width / 2,
			y: icon.y + icon.height / 2,
		});
		const frame = 'document.querySelector("[data-quick-code] path")?.getAttribute("d")';
		await desk.wait('!!document.querySelector("[data-quick-preview] [data-remaining]")');
		const first = await desk.evaluate<string>(frame);
		assert.ok(first);
		assert.match(await desk.text("[data-scan-tip]"), /易扫模式/);
		assert.ok((await desk.box("[data-quick-code] svg")).width <= 360);
		if (process.env.PI_ROAM_SHOTS) await desk.screenshot(join(process.env.PI_ROAM_SHOTS, "preview.png"));
		await desk.wait(`${frame}!==${JSON.stringify(first)}`);
		await desk.click("[data-pi-remote]");
		await desk.wait('!!document.querySelector("[data-remote-console] [data-quick-code] svg")');
		assert.equal(await desk.evaluate(frame), first);
		assert.equal(await desk.evaluate('document.body.innerText.includes("demo.example.test")'), false);
		const phone = await session(main, false);
		await phone.wait('!!document.querySelector("[data-peer]")');
		if (process.env.PI_ROAM_SHOTS) await desk.screenshot(join(process.env.PI_ROAM_SHOTS, "console.png"));
		assert.equal(
			await phone.evaluate('document.querySelector("[data-remote-console]").scrollWidth<=innerWidth'),
			true,
		);
		await phone.click("[data-quick-make]");
		await phone.wait('!!document.querySelector("[data-quick-code] svg")');
		await phone.click("[data-quick-pair] button");
		assert.match(await phone.text("[data-scan-tip]"), /静态码/);
		await phone.click("[data-scope=pi]");
		await phone.wait('!!document.querySelector("[data-invite-scope]")');
		const other = await session(visitor, false);
		await other.wait('!!document.querySelector("[data-devices]")');
		assert.equal(
			await other.evaluate('document.querySelectorAll("[data-peer],[data-quick-make],[data-quick-code]").length'),
			0,
		);
		for (const page of pages) assert.deepEqual(page.errors, []);
	},
);
