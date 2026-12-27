import assert from "node:assert/strict";
import { it } from "node:test";
import {
	type ConversationId,
	type EntryId,
	type RunEnd,
	ROOT_CONVERSATION_ID as root,
	type TaskId,
} from "@earendil-works/pi-roam/v1/worker";
import { shouldNotify } from "../worker.ts";

const taskId = 1 as TaskId;
const answer = {
	kind: "answered",
	reason: "answer",
	first: 1 as EntryId,
	answer: 2 as EntryId,
	last: 2 as EntryId,
	taskId,
} satisfies RunEnd;

it("only the selected main conversation notifies, including after switching branches", () => {
	const other = 2 as ConversationId;
	assert.equal(shouldNotify(answer, root, root), true);
	assert.equal(shouldNotify(answer, other, root), false);
	assert.equal(shouldNotify(answer, root, other), false);
	assert.equal(shouldNotify(answer, other, other), true);
});

it("stopped, failed, interrupted and terminating runs are not completed replies", () => {
	for (const reason of ["aborted", "model_error", "interrupted"] as const)
		assert.equal(shouldNotify({ kind: "unanswered", reason, taskId }, root, root), false);
	assert.equal(shouldNotify({ ...answer, cut: "faulted" }, root, root), false);
	assert.equal(shouldNotify({ ...answer, reason: "terminate" }, root, root), false);
});
