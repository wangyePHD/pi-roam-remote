// Only a reusable Radius route. Never accept a grant, invite, fragment, or account secret.
export function regularEntry(value: string | null | undefined): string | undefined {
	if (!value || value.length > 1024 || !/^https:\/\/radius\.earendil\.com\/pi\/[^/?#\\]+\/[^/?#\\]+\/?$/.test(value))
		return;
	const url = new URL(value);
	if (url.href !== value) return;
	const [, , org, server] = url.pathname.split("/");
	try {
		const parts = [org, server].map(decodeURIComponent);
		if (["link", "join", "invite"].includes(parts[0].toLowerCase())) return;
		for (const part of parts) {
			if (
				!part.trim() ||
				part === "." ||
				part === ".." ||
				part === "_pi-roam" ||
				part === "_p4" ||
				/[&#?/%\\]/.test(part) ||
				[...part].some((c) => c.charCodeAt(0) < 32 || c.charCodeAt(0) === 127)
			)
				return;
		}
	} catch {
		return;
	}
	return url.href.replace(/\/$/, "");
}
