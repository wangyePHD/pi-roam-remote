import { constant, defineFacet, forbidden, type SessionId, type SignInId } from "@earendil-works/pi-roam/v1";
import { admitOwner, ServerCommands, serveSelections } from "@earendil-works/pi-roam/v1/server";
import { SessionPresence } from "@earendil-works/pi-roam/v1/sessions";
import { Client, Connections, feeds, QuickPair } from "./contract.ts";
import { issueQuickPair } from "./quick-pair.ts";

export default defineFacet((host) => {
	serveSelections(host, Object.values(feeds));
	host.serve(
		QuickPair,
		(_, person, _access, self) => {
			if (person.kind !== "person" || !person.signIn) throw forbidden("Sign in as the Pi owner");
			const commands = self.registry(ServerCommands);
			return { issue: (ctx) => issueQuickPair(commands.value, ctx) };
		},
		{ admit: admitOwner },
	);
	host.serve(Client, () => ({ connected: constant(true) }));
	host.serve(Connections, (_, owner, self) => {
		if (owner.kind !== "person") throw forbidden("Sign in to list devices");
		const online = self.derive([host.references(Client), host.references(SessionPresence)], ([clients, views]) => {
			const logins = new Map<SignInId, { label: string; pages: Set<string>; sessions: Set<SessionId> }>();
			for (const c of clients) {
				const who = c.principal;
				if (!c.incarnation || who?.kind !== "person" || who.person !== owner.person || !who.signIn) continue;
				const row = logins.get(who.signIn) ?? {
					label: c.params.label,
					pages: new Set<string>(),
					sessions: new Set<SessionId>(),
				};
				row.pages.add(c.incarnation);
				logins.set(who.signIn, row);
			}
			for (const v of views) {
				const who = v.principal;
				if (!v.incarnation || who?.kind !== "person" || who.person !== owner.person || !who.signIn) continue;
				const client = logins.get(who.signIn);
				if (client?.pages.has(v.incarnation)) client.sessions.add(v.params.session);
			}
			return Array.from(logins, ([id, client]) => ({ id, label: client.label, open: Array.from(client.sessions) }));
		});
		return { online };
	});
});
