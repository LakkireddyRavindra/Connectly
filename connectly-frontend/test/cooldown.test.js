import test from "node:test";
import assert from "node:assert/strict";
import { remainingTime } from "../src/cooldown.js";

test("countdown supports long durations and unlocks at the deadline", () => {
  const deadline = "2026-01-03T00:00:00Z";
  const end = Date.parse(deadline);
  assert.equal(remainingTime(deadline, end - 90061000), "25:01:01");
  assert.equal(remainingTime(deadline, end - 1), "00:00:01");
  assert.equal(remainingTime(deadline, end), "");
  assert.equal(remainingTime(deadline, end + 1), "");
  assert.equal(remainingTime(null, end), "");
});
