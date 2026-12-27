import { execFile } from "node:child_process";
import { contribute, defineFacet } from "@earendil-works/pi-roam/v1";
import { conversationId } from "@earendil-works/pi-roam/v1/harness";
import {
	type ConversationId,
	defineExtension,
	GenerationTask,
	hook,
	type RunEnd,
} from "@earendil-works/pi-roam/v1/worker";
import { HarnessPlugins, SessionHarness, SessionSettings } from "@earendil-works/pi-roam/v1/worker/harness";
import { connect } from "./plugin.ts";

const script = `on run argv
	display notification (item 1 of argv) with title "Pi Roam · 本轮已完成" sound name "Glass"
end run`;

export function shouldNotify(run: RunEnd, current: ConversationId, main: ConversationId) {
	return current === main && run.kind === "answered" && run.reason === "answer" && !run.cut;
}

function notifyMac(name: string) {
	const session = name.replace(/\s+/gu, " ").trim() || "未命名会话";
	execFile("/usr/bin/osascript", ["-e", script, `会话：${session}`], { timeout: 5000 }, (error) => {
		if (error) console.warn("[Pi Remote] macOS 通知发送失败", error.code);
	});
}

export default defineFacet((host) => {
	if (process.platform !== "darwin") return;
	// One worker per session, regardless of how many windows or phones are connected.
	contribute(host, connect.id("completion"), (self) => {
		const settings = self.registry(SessionSettings);
		const harness = self.registry(SessionHarness);
		self.contribute(HarnessPlugins, [
			defineExtension({
				name: connect.id("mac-notification"),
				hooks: [
					hook(GenerationTask, {
						onRunEnd(run, api) {
							const state = settings.value;
							if (
								!state?.known ||
								state.ended ||
								!shouldNotify(run, api.conversationId, conversationId(state.main))
							)
								return;
							const here = harness.value?.objects?.here;
							notifyMac(here?.info.value.name ?? "");
						},
					}),
				],
			}),
		]);
	});
});
