/* The whole life of a demand against the Firestore emulator:
 *   FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 GCLOUD_PROJECT=demo node material.test.js */
const assert = require("node:assert"), { matDemand, matNext, matIn, matOut } = require("./index.js"), { getFirestore } = require("firebase-admin/firestore");
const db = getFirestore(), T = db.doc("teams/t"), plain = (s) => ({ exists: s.exists, data: () => s.data(), ref: s.ref });
const act = async (fn, ref, params, w) => { const before = plain(await ref.get()); await w(); const after = plain(await ref.get()); await fn.run({ params: { team: "t", ...params }, data: { before, after } }); };
const demand = (no, d) => { const r = T.collection("demands").doc(no); return act(matDemand, r, { no }, () => (d === null ? r.delete() : d.chg ? r.update(d) : r.set(d))); };
const task = (id, d) => { const r = T.collection("tasks").doc(id); return act(matNext, r, { task: id }, () => r.update(d)); };
const get = async (id) => (await T.collection("tasks").doc(id).get()).data(), part = async (no, i = 0) => (await T.collection("demands").doc(no).get()).data().parts[i];
const done = (o) => ({ status: "checked", doneAt: Date.now(), ...o }), v = (x) => ({ at: 1, name: "x", value: String(x) });
const line = (n, qty) => ({ id: n, size: "", name: n, unit: "pieces", pic: "", qty }), dem = (no, lines, o) => ({ no, house: "19A", by: "con", byName: "Aslam", at: 1, needBy: 2, note: "", parts: [{ sec: "PPRC", site: false, status: "sent", lines }], ...o });

(async () => {
  await db.recursiveDelete(T);
  await T.set({ ownerUid: "own" });
  for (const [u, d, s] of [["own", "GM"], ["sm", "Store manager"], ["pu", "Purchaser"], ["ad", "Admin"], ["ca", "Cashier"], ["con", "", "contractor"]]) await T.collection("members").doc(u).set({ name: u, designation: d, status: s || "active", managers: u === "own" ? [] : ["own"], phone: "" });
  await T.collection("contractors").doc("c1").set({ n: "Aslam", wa: "03001", locs: ["19A"], uid: "con" });

  // 10 of 20 in the store, the rest from a local vendor; 6 come first, 4 later.
  await demand("1000", dem(1000, [line("elbow", 12), line("pipe", 20)]));
  let t = await get("mt_1000_0"); assert.equal(t.toUid, "sm"); assert.equal(t.title, "Check and order: PPRC"); assert(!t.viewers.includes("con"));
  await demand("1000", { chg: { at: 5, pi: 0, k: 0, to: 10, reason: "less" } }); assert.equal((await get("mt_1000_0")).lines[0].qty, 10); assert.equal((await part("1000")).lines[0].qty, 10);
  await task("mt_1000_0", done()); assert.equal((await get("mt_1000_0")).status, "reopened");       // an old app's empty Done
  await task("mt_1000_0", { ticks: { L0: v(10) } }); assert.deepEqual((await part("1000")).held, [0]); assert.equal((await part("1000")).status, "checking");
  await demand("1000", { chg: { at: 6, pi: 0, k: 0, to: 1 } }); assert.equal((await part("1000")).lines[0].qty, 10);   // marked: he can't any more
  await task("mt_1000_0", done({ ticks: { L0: v(10), L1: v(10), sent: v("") }, vendor: { n: "V", wa: "1" }, dest: "store" }));
  assert.equal((await part("1000")).status, "ready"); assert.equal((await get("mt_1000_0-hand")).lines[1].more, 10);
  const r = "mt_1000_0-recv"; assert.equal((await get(r)).lines[0].qty, 10);
  await task(r, { batches: [{ at: 1, grn: "4821", q: [{ k: 1, qty: 6 }] }], lines: [{ ...line("pipe", 4), k: 1 }], ticks: {} }); assert.equal((await get(r + "-hand0")).lines[0].qty, 6);
  await task(r, done({ ticks: { L1: v(4), grn: v(4822) } })); assert.equal((await get(r + "-hand")).lines[0].qty, 4);
  for (const h of ["mt_1000_0-hand", r + "-hand0", r + "-hand"]) await task(h, done());
  assert.equal((await part("1000")).status, "collected");

  // Not in the store, purchaser, other city, bilty.
  await demand("1001", dem(1001, [line("wire", 6), line("board", 24)]));
  await task("mt_1001_0", done({ how: "buyer", buyer: "pu" })); const b = "mt_1001_0-buy"; assert.equal((await get(b)).toUid, "pu"); assert.equal((await part("1001")).status, "buyer");
  await task(b, { chg: { at: 9, k: 1, from: 24, to: 0, reason: "Wrong size" }, lines: (await get(b)).lines.map((l) => (l.k === 1 ? { ...l, qty: 0 } : l)) }); assert.equal((await part("1001")).lines[1].qty, 0);
  await T.collection("tasks").doc(b).collection("msgs").doc("m1").set({ kind: "photo", checkLine: "bill", text: "", viewers: ["pu"] });
  await task(b, done({ city: "other", ticks: { sent: v(""), bill: v(""), bilty: v(""), biltyNo: v(55810) } })); assert.equal((await get(b + "-bilty")).toUid, "ad");
  assert.equal((await T.collection("tasks").doc(b + "-bilty").collection("msgs").doc("m1").get()).data().checkLine, "in:bill");
  await task(b + "-bilty", done({ ticks: { amount: v("3,500") } })); assert.equal((await get(b + "-bilty-pay")).amount, 3500); assert.equal((await get(b + "-bilty-pay")).toUid, "ca");
  assert.equal((await get(b + "-bilty-match")).biltyNo, "55810");
  assert.equal((await T.collection("tasks").doc(b + "-bilty-match").collection("msgs").get()).size, 1);

  // Straight to the site: contractor receives, admin says not correct, store manager sees both.
  await demand("1002", dem(1002, [line("bricks", 4000)], { parts: [{ sec: "Bricks", site: true, status: "sent", lines: [line("bricks", 4000)] }] }));
  assert.equal((await get("mt_1002_0")).dest, "site");
  await task("mt_1002_0", done({ dest: "site", ticks: { sent: v("") } })); assert.equal((await get("mt_1002_0-site")).toUid, "con");
  await task("mt_1002_0-site", done({ ticks: { L0: v(3800) } })); t = await get("mt_1002_0-bill"); assert.equal(t.site.q[0].qty, 3800); assert.equal((await part("1002")).status, "received");
  await task("mt_1002_0-site-verify", { status: "returned", reason: "Less" }); t = await get("mt_1002_0-bill"); assert.equal(t.ver.ok, false);

  // The last line cancelled closes the card. A refill skips checking and never goes to a contractor.
  await demand("1003", dem(1003, [line("tap", 2)])); await demand("1003", { chg: { at: 1, pi: 0, k: 0, to: 0 } }); assert.equal((await get("mt_1003_0")).status, "cancelled");
  await demand("1004", dem(1004, [line("tap", 2)], { by: "sm", byName: "sm", house: "", refill: true }));
  await task("mt_1004_0", done({ ticks: { sent: v("") } })); await task("mt_1004_0-recv", done({ ticks: { L0: v(2) } })); assert.equal((await get("mt_1004_0-recv-hand")), undefined); assert.equal((await part("1004")).status, "received");

  // Test demand: everything to the owner, and nothing is left when it is deleted.
  await demand("T1", dem(1, [line("tap", 2)], { by: "own", byName: "own", test: true })); t = await get("mt_T1_0"); assert.deepEqual([t.toUid, t.viewers, t.partNo], ["own", ["own"], "T1.1"]);
  await demand("T2", dem(2, [line("tap", 2), line("pipe", 1)], { by: "own", byName: "own", test: true, urgent: true })); assert.equal((await get("mt_T2_0")).urgent, true);
  await task("mt_T2_0", done({ how: "buyer" })); assert.equal((await get("mt_T2_0-buy")).urgent, true);
  await task("mt_T2_0-buy", { urgent: false }); await task("mt_T2_0-buy", done({ ticks: { sent: v("") } })); assert.equal((await get("mt_T2_0-buy-recv")).urgent, false); assert.equal(t.urgent, false);
  await task("mt_T1_0", done({ how: "buyer", buyer: "pu" })); assert.equal((await get("mt_T1_0-buy")).toUid, "own");
  await demand("T1", null); assert.equal((await T.collection("tasks").where("demand", "==", "T1").get()).size, 0);

  // Contractor sign-in: only a listed number with the right code; a new phone takes over his demands.
  const conIn = async (u, how) => { const r = T.collection("conIn").doc(u); await act(matIn, r, { uid: u }, () => how(r)); return (await r.get()).data().res; };
  const ask = (u, wa) => conIn(u, (r) => r.set({ wa, at: 1 })), answer = (u, ans) => conIn(u, (r) => r.update({ ans }));
  await T.collection("contractors").doc("c1").update({ wa: "0300 1234567" });
  assert.match(await ask("p2", "03009999999"), /not in our list/); assert.equal(await ask("p2", "+923001234567"), "wait"); assert.match(await answer("p2", "no"), /did not allow/);
  assert.equal((await T.collection("members").doc("p2").get()).exists, false); assert.equal(await ask("p2", "+923001234567"), "wait"); assert.equal(await answer("p2", "ok"), "ok");
  assert.equal((await T.collection("members").doc("p2").get()).data().status, "contractor"); assert.equal((await T.collection("members").doc("con").get()).exists, false);
  assert.equal((await T.collection("demands").doc("1002").get()).data().by, "p2"); assert.equal((await get("mt_1002_0-site")).toUid, "p2");
  const c1 = await T.collection("contractors").doc("c1").get(); await matOut.run({ params: { team: "t", id: "c1" }, data: c1 }); assert.equal((await T.collection("members").doc("p2").get()).exists, false);
  console.log("material: all steps ok"); process.exit(0);
})().catch((e) => { console.error(e); process.exit(1); });
