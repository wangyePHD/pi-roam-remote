import { arr, attention, bool, method, obj, Server, SessionId, SignInId, str } from "@earendil-works/pi-roam/v1";
import { SessionWorkspace } from "@earendil-works/pi-roam/v1/sessions";
import { connect } from "./plugin.ts";
export const RemoteApp = connect.app("console");
export const QuickPair = connect.remote("pair", {
	version: 1,
	params: {},
	hostAddress: () => Server(),
	admission: obj({}),
	state: {},
	methods: { issue: method(undefined, obj({ code: str(), message: str() })) },
});
export const clientLabel = str({ max: 48 });
export const Client = connect.remote(
	"client",
	{ version: 1, hostAddress: () => Server(), params: { label: clientLabel }, state: { connected: bool() } },
	{ linger: false },
);
export const Connections = connect.remote(
	"connections",
	{
		version: 1,
		params: {},
		hostAddress: () => Server(),
		state: { online: arr(obj({ id: SignInId, label: clientLabel, open: arr(SessionId) })) },
	},
	{ linger: false },
);
function sessions(name: string, state?: "working" | "needs-you" | "failed") {
	return connect.selection(name, {
		kinds: [SessionWorkspace],
		depth: "below",
		...(state ? { where: attention(state) } : {}),
		sort: [{ by: "touchedAt", dir: "desc" }],
	});
}
export const feeds = {
	recent: sessions("recent"),
	working: sessions("working", "working"),
	waiting: sessions("waiting", "needs-you"),
	failed: sessions("failed", "failed"),
};
