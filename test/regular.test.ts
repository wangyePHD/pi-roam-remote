import assert from "node:assert/strict";
import { it } from "node:test";
import { regularEntry } from "../regular.ts";

it("reusable pairing accepts only the official Radius server page", () => {
	const route = "https://radius.earendil.com/pi/org_test/demo";
	assert.equal(regularEntry(route), route);
	assert.equal(regularEntry(route + "/"), route);
	for (const item of [
		null,
		undefined,
		"",
		route + "?code=fake",
		route + "#auth=fake",
		route + "/secret",
		route + "/../demo",
		route.replace("org_test", "%6cink"),
		route.replace("org_test", "join"),
		route.replace("org_test", "%2f"),
		route.replace("org_test", "%0a"),
		route.replace("org_test", "%zz"),
		route.replace("https:", "http:"),
		route.replace(".com/", ".com.test/"),
		route.replace("radius.", "someone@radius."),
		"https://example.rdtun.com/__grant?token=fake",
	])
		assert.equal(regularEntry(item), undefined, item ?? "missing");
});
