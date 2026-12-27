import type { Context } from "@earendil-works/pi-roam/v1";
import type { ServerCommand } from "@earendil-works/pi-roam/v1/server";

const unavailable = (message: string) => ({ code: "", message });

// Only the Pi currently serving this page. The phone never receives the account bearer.
export async function issueQuickPair(commands: ReadonlyMap<string, ServerCommand>, ctx: Context) {
	const status = commands.get("radius-status");
	const open = commands.get("radius-open");
	if (!status || !open) return unavailable("此版本的 Radius 不支持快速连接，请使用普通入口。");
	const current = (await status.run(ctx)) as {
		server?: string;
		name?: string;
		remote?: { status: { status: string } };
	} | null;
	if (!current?.server || (current.remote && current.remote.status.status !== "online")) {
		return unavailable("请在 Global → Radius 开启 Remote access，等待 Online 后重试。");
	}
	const answer = await open.run(ctx, { server: current.server, path: "/_pi-roam/sign-in/radius/" });
	if (answer && typeof answer === "object" && "kind" in answer) {
		if (answer.kind === "grant" && "url" in answer && typeof answer.url === "string" && URL.canParse(answer.url)) {
			const url = new URL(answer.url);
			if (url.protocol === "https:" && !url.username && !url.password) {
				const name = encodeURIComponent(current.name || "我的 Pi");
				return { code: `pi-remote:open:${name}\n${answer.url}`, message: "" };
			}
		}
		if (answer.kind === "signedOut") return unavailable("请先在这台电脑的 Global → Radius 登录。");
		if (answer.kind === "notEnabled") return unavailable("当前 Radius 账号未开放快速连接，请使用普通入口。");
	}
	return unavailable("Radius 未能打开这台 Pi。请检查远程访问状态或使用普通入口。");
}
