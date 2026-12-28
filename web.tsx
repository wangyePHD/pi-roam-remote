import { IconButton, Tooltip } from "@earendil-works/elanor-react";
import { defineFacet, Translations } from "@earendil-works/pi-roam/v1";
import {
	appView,
	command,
	createPortal,
	homePath,
	navigate,
	pageHold,
	plugin,
	useCommand,
	useHeld,
	useMe,
	usePageSlot,
} from "@earendil-works/pi-roam/v1/web";
import { useLayoutEffect, useState } from "react";
import { Console } from "./console.tsx";
import { Client, clientLabel, RemoteApp } from "./contract.ts";
import { RegularConnection } from "./pairing.tsx";
import { connect } from "./plugin.ts";
import s from "./screen.module.css";

const messages = connect.messages({ en: { title: "Pi Remote" } });
const shortcut = { id: connect.id("show"), icon: QRIcon, title: messages.message("title") };
const launch = () => navigate(homePath([], RemoteApp));
function QRIcon() {
	return (
		<svg
			aria-hidden="true"
			viewBox="0 0 24 24"
			width="20"
			height="20"
			fill="none"
			stroke="currentColor"
			strokeWidth="1.9"
			strokeLinejoin="round"
		>
			<path d="M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 13v4h3v4m-4-1v1m4-7h4v3m-1 3h2" />
			<path strokeWidth="2.5" d="M5.3 6.5h2.4m8.6 0h2.4m-13.4 11h2.4" />
		</svg>
	);
}

// Keep the built-in rail controls and other plugins' additions in place.
function RailShortcut() {
	const [slot] = useState(() => document.createElement("span"));
	const me = useMe();
	const [hover, setHover] = useState(false);
	const preview = hover && me?.kind === "person" && me.owner;
	useLayoutEffect(() => {
		slot.className = s.shortcut;
		const place = () => {
			if (slot.isConnected && slot.previousElementSibling?.hasAttribute("data-coding-rail-collapse")) return;
			const collapse = document.querySelector("[data-coding-rail-foot] [data-coding-rail-collapse]");
			if (collapse) collapse.after(slot);
			else slot.remove();
		};
		const observer = new MutationObserver(place);
		observer.observe(document.body, { subtree: true, childList: true });
		place();
		return () => {
			observer.disconnect();
			slot.remove();
		};
	}, [slot]);
	return createPortal(
		<Tooltip.Root onOpenChange={(open, details) => setHover(open && details.reason === "trigger-hover")}>
			<Tooltip.Trigger
				delay={350}
				render={<IconButton density="compact" aria-label="Pi Remote" data-pi-remote="" onClick={launch} />}
			>
				<QRIcon />
			</Tooltip.Trigger>
			<Tooltip.Portal>
				<Tooltip.Positioner side="top">
					<Tooltip.Popup data-remote-tip="" className={preview ? s.quickTip : undefined}>
						{preview ? <RegularConnection preview /> : "Pi Remote"}
					</Tooltip.Popup>
				</Tooltip.Positioner>
			</Tooltip.Portal>
		</Tooltip.Root>,
		slot,
	);
}

const labelSlot = plugin(connect.name).pageSlot("label", { initial: "", stored: { version: 1, schema: clientLabel } });
function Status() {
	const [label] = usePageSlot(labelSlot);
	useHeld(Client, { label }, []);
	useCommand(shortcut, launch);
	return <RailShortcut />;
}
function Remote() {
	const [label, rename] = usePageSlot(labelSlot);
	return <Console label={label} rename={rename} />;
}
export default defineFacet((_, self) => {
	self.contribute(Translations, messages.translations);
	appView(self, { id: RemoteApp, component: Remote, icon: QRIcon, title: shortcut.title });
	pageHold(self, Status);
	command(self, shortcut);
});
