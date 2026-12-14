import { test } from "node:test";
import assert from "node:assert/strict";
import axios from "axios";
import { mergeMessages } from "../src/messages.js";

test("History, resync and live events merge in server order without duplicate IDs", () => {
  const messages = mergeMessages(
    [{ id: 5, status: "READ" }, { id: 9 }],
    [{ id: 2 }, { id: 5, content: "sample" }],
  );
  assert.deepEqual(
    messages.map((row) => row.id),
    [2, 5, 9],
  );
  assert.equal(messages[1].status, "READ");
});

async function session(refresh) {
  const original = axios.defaults.adapter;
  axios.defaults.adapter = async (config) => {
    const result = (data) => ({ config, status: 200, data, headers: {} });
    if (config.url === "/auth/login")
      return result({
        accessToken: "initial",
        refreshToken: "original",
        expiresIn: 900,
      });
    if (config.url === "/users/me") return result({ id: 7 });
    if (config.url === "/auth/refresh")
      return result(await refresh(JSON.parse(config.data)));
    if (config.url === "/auth/logout") return result(null);
    if (config.headers.Authorization !== "Bearer rotated")
      throw new axios.AxiosError(
        "Unauthorized",
        "ERR_BAD_REQUEST",
        config,
        null,
        { status: 401 },
      );
    return result("ok");
  };
  try {
    return await import("../src/api.js?case=" + Math.random());
  } finally {
    axios.defaults.adapter = original;
  }
}

test("Concurrent 401 responses share a single refresh and retry", async () => {
  let calls = 0;
  const app = await session(async (body) => {
    assert.equal(body.refreshToken, "original");
    calls++;
    await new Promise((r) => setTimeout(r, 10));
    return { accessToken: "rotated", refreshToken: "next", expiresIn: 900 };
  });
  await app.login({});
  const responses = await Promise.all([
    app.api.get("/one"),
    app.api.get("/two"),
  ]);
  assert.deepEqual(
    responses.map((r) => r.data),
    ["ok", "ok"],
  );
  assert.equal(calls, 1);
  await app.logout();
  await assert.rejects(app.access());
});

test("Refresh failure clears the session without retry loops", async () => {
  let calls = 0;
  const app = await session(() => {
    calls++;
    throw Error("expired");
  });
  await app.login({});
  await assert.rejects(app.api.get("/one"));
  await assert.rejects(app.access());
  assert.equal(calls, 1);
});

test("A late rotation response cannot restore a logged-out session", async () => {
  let release;
  const app = await session(
    () =>
      new Promise((resolve) => {
        release = resolve;
      }),
  );
  await app.login({});
  const rotation = app.access(true);
  await app.logout();
  release({ accessToken: "rotated", refreshToken: "next", expiresIn: 900 });
  await assert.rejects(rotation);
  await assert.rejects(app.access());
});
