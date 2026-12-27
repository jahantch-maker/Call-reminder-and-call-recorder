/* Material demands: the cloud part. The phone sends a demand (teams/{t}/demands/{no}) and marks its own step Done; this opens
 * the next step, exactly like plotNext does for Plot files. A material step is a normal team task with mat: true and
 *   demand, pi (which part), partNo "1000.3", mstep, sec, house, needBy, refill, test, con { uid, name, wa } (the contractor),
 *   lines [{ k, id, size, name, unit, pic, qty, … }] (k = the line's place in the demand, the same in every step), ticks {}.
 * Steps: check (in stock?) → hand (collect) and, for what is not in stock, buy (purchaser) → bilty (admin) → pay (cashier) + match
 *   (store manager), or straight to recv (goods reach the store), or site (contractor) + bill (store manager) → verify (admin).
 * Who gets a step, its time and what must be filled in: config/storeFlow (website Settings › Material › Steps and people).
 * A test demand (test: true) gives every step to the owner. Task ids are fixed by what caused them, so a retry makes nothing twice.
 */
const { onDocumentWritten, onDocumentDeleted } = require("firebase-functions/v2/firestore");
const { FieldValue } = require("firebase-admin/firestore");

const STEPS = {
  check: { t: "Check and order", who: "Store manager", time: "h3" },
  buy: { t: "Buy", who: "Purchaser", time: "d1" },
  site: { t: "Receive at site", who: "contractor", time: "h4" },
  verify: { t: "Verify at site", who: "Admin", time: "h3" },
  bilty: { t: "Receive bilty", who: "Admin", time: "d1" },
  pay: { t: "Pay bilty", who: "Cashier", time: "d1" },
  recv: { t: "Receive goods + GRN", who: "Store manager", time: "d1" },
  hand: { t: "Hand over", who: "Store manager", time: "d2" },
};
// The two other GRN cards belong to the same person, with the same time, as "Receive goods + GRN".
const LIKE = { match: "recv", bill: "recv" };
const TITLE = { match: "Match + GRN", bill: "Bill + GRN" };
const num = (v) => Number(String(v === undefined || v === null ? "" : v).replace(/,/g, "")) || 0;
const nameOf = (l) => [l.name, l.size].filter(Boolean).join(" ");
const tick = (t, k) => (t.ticks || {})[k];
const qtyOf = (t, l) => { const v = tick(t, "L" + l.k); return v ? num(v.value) : 0; };
const isDone = (t) => t.doneAt > 0 && ["checked", "done"].includes(t.status);
const isOpen = (t) => ["sent", "seen", "dated", "reopened"].includes(t.status);

/** Check and order: what is in the store and what must be bought. */
function split(t) {
  const have = [], buy = [];
  (t.lines || []).forEach((l) => {
    const n = t.refill ? 0 : Math.min(qtyOf(t, l), l.qty);
    if (n > 0) have.push({ ...l, qty: n, more: l.qty - n });
    if (l.qty > n) buy.push({ ...l, qty: l.qty - n });
  });
  return { have, buy };
}

/** Why a Done can't be used (an old app version that doesn't show the checklist), or "". */
function missing(t) {
  if (t.mstep === "check") return split(t).buy.length && t.how !== "buyer" && !tick(t, "sent") ? "items" : "";
  if (t.mstep === "buy") return tick(t, "sent") ? "" : "order";
  if (["recv", "match"].includes(t.mstep)) return (t.batches || []).length || t.lines.some((l) => qtyOf(t, l) > 0) ? "" : "quantity";
  if (t.mstep === "site") return t.lines.some((l) => qtyOf(t, l) > 0) ? "" : "quantity";
  if (t.mstep === "bilty") return num((tick(t, "amount") || {}).value) > 0 ? "" : "amount";
  return "";
}

/** Where one part of a demand stands for the contractor, from all its tasks. */
function partStatus(tasks) {
  const open = (s) => tasks.find((t) => t.mstep === s && isOpen(t)), done = (s) => tasks.some((t) => t.mstep === s && isDone(t));
  const c = open("check"), b = open("buy");
  if (c) return Object.keys(c.ticks || {}).length || c.how ? "checking" : "sent";
  if (open("hand")) return "ready";
  if (b) return tick(b, "sent") ? "ordered" : "buyer";
  if (["bilty", "match", "recv", "site"].some(open)) return "ordered";
  return done("hand") ? "collected" : done("site") || done("recv") || done("match") ? "received" : "cancelled";
}

module.exports = ({ db, dueOf, FALLBACK }) => {
  /** Everything one run needs: the people, their working hours and the owner's step settings. */
  async function load(teamRef) {
    const [flow, team, members, desig, hol, seats] = await Promise.all([
      teamRef.collection("config").doc("storeFlow").get(), teamRef.get(), teamRef.collection("members").get(),
      teamRef.collection("config").doc("designations").get(), teamRef.collection("config").doc("holidays").get(), teamRef.collection("seats").get(),
    ]);
    const S = {}; seats.docs.forEach((d) => (S[d.id] = d.data()));
    const tts = (desig.data() || {}).timetables || [], days = new Set(((hol.data() || {}).dates || []).map((h) => h.d));
    const people = members.docs.map((d) => ({ uid: d.id, ...d.data() })).filter((m) => ["active", "contractor"].includes(m.status))
      .map((m) => ({ ...m, name: (S[m.seatId] || {}).name || m.name || "", phone: (S[m.seatId] || {}).phone || m.phone || "" }));
    return {
      flow: flow.data() || {}, owner: (team.data() || {}).ownerUid || "", people,
      calOf: (m) => { const t = tts.find((x) => x.id === (S[m.seatId] || {}).timetable) || FALLBACK; return { start: t.start, end: t.end, off: t.off || [], hol: days }; },
    };
  }

  /** The person a step goes to, and a warning for the Timeline when nobody is chosen for it. */
  function doerOf(x, step, base, picked) {
    const find = (u) => x.people.find((m) => m.uid === u), office = x.people.filter((m) => m.status === "active"), owner = find(x.owner);
    if (base.test) return { to: owner };
    if (step === "site") return find(base.con.uid) ? { to: find(base.con.uid) } : { ...doerOf(x, "recv", base), warn: `⚠ ${base.con.name || "The contractor"} is not on the app, so this came to the store manager` };
    const s = LIKE[step] || step, want = (x.flow.who || {})[s] || STEPS[s].who, list = [].concat(want);
    const to = (picked && office.find((m) => m.uid === picked)) || list.map((w) => office.find((m) => m.uid === w)).find(Boolean)
      || office.find((m) => list.includes(m.designation)) || office.find((m) => (m.also || []).some((a) => list.includes(a)));
    return to ? { to } : { to: owner, warn: `⚠ Nobody is chosen for “${STEPS[s].t}”. Pick a person on the website: Settings › Material › Steps and people` };
  }

  const give = async (teamRef, x, id, step, base, from, { lines, event, picked, extra }) => {
    const { to, warn } = doerOf(x, step, base, picked);
    if (!to) return null;
    const s = LIKE[step] || step, now = Date.now(), time = (x.flow.time || {})[s] || STEPS[s].time, n = Number(time.slice(1)) || 1, hrs = time[0] === "h";
    const timer = hrs ? "Working hours" : "Working days", days = hrs ? null : n, hours = hrs ? n : null, due = dueOf(timer, days, hours, now, x.calOf(to));
    // The contractor sees his own cards only, never the office's.
    const seen = x.people.filter((m) => m.status === "active" || m.uid === to.uid).map((m) => m.uid);
    const giver = from.uid === base.con.uid && from.uid !== to.uid ? [] : [from.uid, ...(from.managers || [])];
    const viewers = Array.from(new Set([to.uid, ...(to.managers || []), ...giver].filter((u) => seen.includes(u))));
    const label = step === "check" && base.refill ? "Order" : TITLE[step] || STEPS[step].t;
    const doc = {
      title: `${label}: ${base.sec}`, fromUid: from.uid, fromName: from.name || "", toUid: to.uid, toName: to.name || "", toPhone: to.phone || "",
      viewers: base.test ? [x.owner] : viewers, createdAt: now, updatedAt: now, deadline: due, urgent: !!base.urgent, dateBy: "giver", due, firstDue: due, status: "dated",
      seenAt: 0, doneAt: 0, checkedAt: 0, moreDue: 0, moreReason: "", moreAt: 0, reason: "", passedTo: "",
      askAt: 0, stuckAt: 0, stuckText: "", lastMsgAt: 0, lastMsgBy: "", lastMsgText: "", photoProof: false, proofAt: 0, deliveredAt: 0,
      locked: true, freeExt: 0, extCount: 0, reminderAt: 0, nPhoto: 0, nVoice: 0, nBy: {},
      events: [{ at: now, text: event }, ...(warn ? [{ at: now, text: warn }] : [])],
      ...base, mat: true, mstep: step, role: step === "site" ? "Contractor" : [].concat((x.flow.who || {})[s] || STEPS[s].who).find((w) => !x.people.some((m) => m.uid === w)) || STEPS[s].who,
      fromRole: from.role2 || "", lines, ticks: {}, waitAt: 0, timer, days, hours, dueSet: false, ...(extra || {}),
    };
    try { await teamRef.collection("tasks").doc(id).create(doc); }
    catch (e) { if (e.code !== 6) throw e; return null; }   // 6 = ALREADY_EXISTS: made by an earlier try
    return doc;
  };

  /** Photos of one card shown inside the next: the Timeline messages are copied, marked with where they belong. */
  async function copyPhotos(teamRef, fromId, toId, viewers, mark) {
    const msgs = (await teamRef.collection("tasks").doc(fromId).collection("msgs").get()).docs, to = teamRef.collection("tasks").doc(toId);
    let n = 0;
    for (const m of msgs) {
      const d = m.data(), line = mark(d); if (!line || d.text === "\u0001deleted") continue;
      await to.collection("msgs").doc(m.id).set({ ...d, checkLine: line, viewers, seenBy: {}, playedBy: {} });
      if (d.kind === "photo") n++;
    }
    if (n) await to.update({ nPhoto: FieldValue.increment(n) });
  }

  /** The demand's own copy for the contractor: each part's status, which lines he can no longer change, and his news. */
  async function sync(teamRef, demand, news, asked) {
    const ref = teamRef.collection("demands").doc(demand);
    const tasks = (await teamRef.collection("tasks").where("demand", "==", demand).get()).docs.map((d) => d.data()).filter((t) => t.mat);
    await db.runTransaction(async (tr) => {
      const s = await tr.get(ref); if (!s.exists) return;
      const parts = s.data().parts.map((p, i) => {
        const mine = tasks.filter((t) => t.pi === i); if (!mine.length) return p;
        const c = mine.find((t) => t.mstep === "check"), free = c && isOpen(c) && c.how !== "buyer" && !tick(c, "sent");
        const site = mine.some((t) => t.mstep === "site" && t.status !== "cancelled");
        const lines = p.lines.map((l, k) => ({ ...l, ...(asked && asked[i] && k in asked[i] ? { qty: asked[i][k] } : {}) }));
        return { ...p, status: partStatus(mine), site: c && isOpen(c) ? p.site : site, lines, held: lines.map((_, k) => k).filter((k) => !free || tick(c, "L" + k)) };
      });
      const same = JSON.stringify(parts) === JSON.stringify(s.data().parts);
      if (!same || news.length) tr.update(ref, { parts, ...(news.length ? { news: [...(s.data().news || []), ...news].slice(-40) } : {}) });
    });
  }

  /** Changes one line of a part everywhere it is still open: the asked quantity goes from [from] to [to]. */
  async function changeLine(teamRef, t, k, from, to) {
    const all = (await teamRef.collection("tasks").where("demand", "==", t.demand).get()).docs.filter((d) => d.data().mat && d.data().pi === t.pi && isOpen(d.data()));
    for (const d of all) {
      const o = d.data(), lines = (o.lines || []).map((l) => (l.k === k && l.qty === from ? { ...l, qty: to } : l));
      if (JSON.stringify(lines) === JSON.stringify(o.lines) && lines.some((l) => l.qty > 0)) continue;
      if (["hand", "pay", "bilty"].includes(o.mstep)) continue;
      // Nothing left on this card: it closes by itself.
      await d.ref.update({ lines, updatedAt: Date.now(), ...(lines.every((l) => l.qty <= 0) && !(o.batches || []).length ? { status: "cancelled", events: FieldValue.arrayUnion({ at: Date.now(), text: "Nothing left on this card, closed by itself" }) } : {}) });
    }
  }

  const said = (pi, sec, text) => ({ at: Date.now(), pi, text: `${sec}: ${text}` });

  const matDemand = onDocumentWritten({ document: "teams/{team}/demands/{no}", region: "asia-south1", retry: true }, async (event) => {
    const teamRef = db.doc(`teams/${event.params.team}`), no = event.params.no;
    const a = event.data.after.exists ? event.data.after.data() : null, b = event.data.before.exists ? event.data.before.data() : null;
    if (!a) {   // Deleted by the owner (any demand): its tasks with their Timelines and its photos go too.
      const old = await teamRef.collection("tasks").where("demand", "==", no).get();
      for (const d of old.docs) await db.recursiveDelete(d.ref);
      return db.recursiveDelete(event.data.before.ref.collection("photos"));
    }
    if (!b) {
      const x = await load(teamRef), cons = (await teamRef.collection("contractors").get()).docs.map((d) => d.data());
      const own = cons.find((c) => c.uid === a.by), by = x.people.find((m) => m.uid === a.by) || { uid: a.by, name: a.byName || "", managers: [] };
      // A demand raised by the office for a location belongs to that location's contractor.
      const c = a.refill ? null : own || cons.find((k) => (k.locs || []).includes(a.house)), cm = c && x.people.find((m) => m.uid === c.uid);
      const con = a.test ? { uid: a.by, name: by.name, wa: by.wa || by.phone || "" } : c ? { uid: c.uid || a.by, name: c.n || (cm || {}).name || "", wa: c.wa || "" } : { uid: a.by, name: by.name, wa: by.wa || by.phone || "" };
      await event.data.after.ref.update({ con: con.uid, conName: con.name, opened: Date.now() });
      for (let i = 0; i < a.parts.length; i++) {
        const p = a.parts[i], num1 = (a.test ? "T" : "") + a.no;
        const base = { demand: no, pi: i, partNo: `${num1}.${i + 1}`, sec: p.sec, house: a.house || "", needBy: a.needBy || 0, note: a.note || "", notePhotos: a.notePhotos || [], voice: a.voice || null, refill: !!a.refill, test: !!a.test, urgent: !!a.urgent, con };
        await give(teamRef, x, `mt_${no}_${i}`, "check", base, { ...by, role2: c && c.uid === a.by ? "contractor" : by.designation || "" }, {
          lines: p.lines.map((l, k) => ({ ...l, k })), event: `Demand ${num1} sent by ${by.name}`, extra: { dest: p.site && !a.refill ? "site" : "store", ...(a.refill ? { how: "vendor" } : {}) },
        });
      }
      return;
    }
    // The contractor changed or cancelled a line himself: allowed until the store has marked it.
    if (a.chg && a.chg.at !== (b.chg || {}).at) {
      const { pi, k, to, reason } = a.chg, ref = teamRef.collection("tasks").doc(`mt_${no}_${pi}`), t = (await ref.get()).data(), l = t && (t.lines || []).find((z) => z.k === k);
      const n = Math.max(0, Math.min(99999, Math.floor(Number(to))));
      if (!l || !Number.isFinite(n)) return;
      if (!isOpen(t) || t.how === "buyer" || tick(t, "sent") || tick(t, "L" + k)) return sync(teamRef, no, [said(pi, t.sec, `${nameOf(l)} is already being handled. Call the store manager to change it`)]);
      const from = l.qty;
      await changeLine(teamRef, t, k, from, n);
      await ref.update({ events: FieldValue.arrayUnion({ at: Date.now(), text: `✎ ${a.conName || a.byName || "Contractor"} ${n ? `changed ${nameOf(l)}: ${from} → ${n}` : `cancelled ${nameOf(l)}`}${reason ? ` · “${reason}”` : ""}` }) });
      return sync(teamRef, no, [], { [pi]: { [k]: n } });
    }
  });

  const matNext = onDocumentWritten({ document: "teams/{team}/tasks/{task}", region: "asia-south1", retry: true }, async (event) => {
    const t = event.data.after.exists ? event.data.after.data() : null, b = event.data.before.exists ? event.data.before.data() : null;
    if (!t || !t.mat || !b) return;
    const teamRef = db.doc(`teams/${event.params.team}`), id = event.params.task, ref = event.data.after.ref, me = t.toName || t.role;
    const doneNow = isDone(t) && !isDone(b), backNow = t.status === "returned" && b.status !== "returned";
    const more = (t.batches || []).slice((b.batches || []).length), chg = t.chg && t.chg.at !== (b.chg || {}).at ? t.chg : null;
    const news = []; let asked = null;

    if (doneNow && missing(t)) {
      return ref.update({ status: "reopened", doneAt: 0, checkedAt: 0, due: 0, dueSet: false, reason: "Update RB360 first, then open this card and fill in its list",
        events: FieldValue.arrayUnion({ at: Date.now(), text: "↩ Opened again: the list on this card was not filled in. Update RB360 first" }) });
    }
    if (chg) {
      const l = (t.lines || []).find((z) => z.k === chg.k) || {};
      await changeLine(teamRef, t, chg.k, chg.from, chg.to);
      const line = ((await teamRef.collection("demands").doc(t.demand).get()).data() || {}).parts;
      if (line && line[t.pi] && line[t.pi].lines[chg.k]) asked = { [t.pi]: { [chg.k]: Math.max(0, num(line[t.pi].lines[chg.k].qty) + chg.to - chg.from) } };
      news.push(said(t.pi, t.sec, `${nameOf(l)} ${chg.to ? `changed from ${chg.from} to ${chg.to}` : "cancelled"}${chg.reason ? `. Reason: ${chg.reason}` : ""}`));
    }

    if (doneNow || backNow || more.length) {
      const x = await load(teamRef), from = { ...(x.people.find((m) => m.uid === t.toUid) || { uid: t.toUid, name: t.toName, managers: [] }), role2: String(t.role || "").toLowerCase() };
      const base = { demand: t.demand, pi: t.pi, partNo: t.partNo, sec: t.sec, house: t.house, needBy: t.needBy, note: t.note || "", notePhotos: t.notePhotos || [], voice: t.voice || null, refill: !!t.refill, test: !!t.test, urgent: !!t.urgent, con: t.con };
      const go = (tail, step, o) => give(teamRef, x, `${id}-${tail}`, step, base, from, o);
      const v = t.vendor || {}, ev = `Opened when ${me} finished “${t.title}”`;
      /** Goods are on the way: to the site (contractor receives, store manager does bill + GRN) or to the store. */
      const coming = async (lines, dest) => {
        if (dest === "site" && !t.refill) {
          await go("bill", "bill", { lines, event: ev, extra: { vendor: v, dest } });
          // The contractor can't read the office's settings or people: what his card needs travels with it.
          const sm = doerOf(x, "recv", base).to || {};
          await go("site", "site", { lines, event: ev, extra: { vendor: { n: v.n || "" }, dest, billTask: `${id}-bill`, sitePhoto: x.flow.sitePhoto !== false, office: { n: sm.name || "", wa: sm.wa || sm.phone || "" } } });
        } else await go("recv", "recv", { lines, event: ev, extra: { vendor: v, dest: "store" } });
        news.push(said(t.pi, t.sec, dest === "site" ? "ordered, it comes to your site" : "ordered"));
      };
      /** Goods are in the store: he can come and collect (a refill just ends here). */
      const ready = async (tail, lines) => {
        lines = lines.filter((l) => l.qty > 0); if (!lines.length) return;
        if (t.refill) return void news.push(said(t.pi, t.sec, "reached the store"));
        await go(tail, "hand", { lines, event: `Ready, ${(t.con || {}).name || "the contractor"} is told to come and collect` });
        news.push(said(t.pi, t.sec, `ready, come and collect ${lines.length === 1 ? `${lines[0].qty} ${lines[0].unit || ""} ${nameOf(lines[0])}`.replace(/\s+/g, " ") : lines.length + " items"}`));
      };

      if (doneNow && t.mstep === "check") {
        const { have, buy } = split(t);
        await ready("hand", have);
        if (buy.length && t.how === "buyer") { await go("buy", "buy", { lines: buy, event: `To purchaser from ${me}`, picked: t.buyer, extra: { dest: t.dest || "store", city: "local" } }); news.push(said(t.pi, t.sec, "with the purchaser")); }
        else if (buy.length) await coming(buy, t.dest || "store");
      }
      if (doneNow && t.mstep === "buy") {
        if (t.city === "other") {
          const d = await go("bilty", "bilty", { lines: t.lines, event: ev, extra: { vendor: v, biltyNo: (tick(t, "biltyNo") || {}).value || "", dest: "store", buyer: t.toUid } });
          if (d) await copyPhotos(teamRef, id, `${id}-bilty`, d.viewers, (m) => ({ bill: "in:bill", bilty: "in:bilty" })[m.checkLine]);
        } else await coming(t.lines, t.dest || "store");
      }
      if (doneNow && t.mstep === "bilty") {
        const extra = { vendor: v, biltyNo: t.biltyNo || "", amount: num((tick(t, "amount") || {}).value), dest: "store", buyer: t.buyer || "" }, keep = (m) => (/^in:/.test(m.checkLine || "") ? m.checkLine : "");
        const p = await go("pay", "pay", { lines: t.lines, event: ev, extra }), m = await go("match", "match", { lines: t.lines, event: ev, extra });
        if (p) await copyPhotos(teamRef, id, `${id}-pay`, p.viewers, keep);
        if (m) await copyPhotos(teamRef, id, `${id}-match`, m.viewers, keep);
      }
      if (["recv", "match"].includes(t.mstep)) {
        const had = (t.batches || []).length - more.length;
        for (let i = 0; i < more.length; i++) await ready(`hand${had + i}`, (more[i].q || []).map((g) => ({ ...(t.lines.find((l) => l.k === g.k) || {}), ...g, more: 0 })));
        if (doneNow) await ready("hand", t.lines.map((l) => ({ ...l, qty: qtyOf(t, l), more: 0 })));
        if (doneNow && t.restClosed) news.push(said(t.pi, t.sec, `the rest is not coming. Reason: ${t.restClosed}`));
      }
      if (doneNow && t.mstep === "site") {
        const q = t.lines.map((l) => ({ k: l.k, qty: qtyOf(t, l) }));
        if (t.billTask) await teamRef.collection("tasks").doc(t.billTask).update({ site: { at: t.doneAt, name: me, q }, events: FieldValue.arrayUnion({ at: Date.now(), text: `📍 ${me} received at site: ${q.map((g) => g.qty).join(", ")}` }) }).catch((e) => { if (e.code !== 5) throw e; });
        const d = await go("verify", "verify", { lines: t.lines.map((l, i) => ({ ...l, got: q[i].qty })), event: ev, extra: { vendor: { n: v.n || "" }, dest: "site", billTask: t.billTask || "", gotAt: t.doneAt } });
        const goods = (m) => (m.checkLine === "goods" ? "in:goods" : "");
        if (d) await copyPhotos(teamRef, id, `${id}-verify`, d.viewers, goods);
        const bill = t.billTask && (await teamRef.collection("tasks").doc(t.billTask).get()).data();
        if (bill) await copyPhotos(teamRef, id, t.billTask, bill.viewers, goods);
      }
      if ((doneNow || backNow) && t.mstep === "verify") {
        const ok = doneNow, bill = t.billTask && (await teamRef.collection("tasks").doc(t.billTask).get()).data();
        if (bill) {
          await teamRef.collection("tasks").doc(t.billTask).update({ ver: { ok, at: Date.now(), name: me, reason: ok ? "" : t.reason || "" }, events: FieldValue.arrayUnion({ at: Date.now(), text: ok ? `✓ ${me} verified the goods at site` : `✗ ${me}: not correct · “${t.reason || ""}”` }) });
          if (!ok) await copyPhotos(teamRef, id, t.billTask, bill.viewers, (m) => (/^in:/.test(m.checkLine || "") ? "" : "ver"));
        }
        if (!ok) news.push(said(t.pi, t.sec, `the office checked the site: not correct. ${t.reason || ""}`.trim()));
      }
      if (doneNow && t.mstep === "hand") news.push(said(t.pi, t.sec, "collected from the store"));
    }
    // Only what the contractor can see differently needs a new copy (seen marks and messages do not).
    const sig = (d) => JSON.stringify([d.status, Object.keys(d.ticks || {}).sort(), d.how || "", d.lines]);
    if (news.length || doneNow || backNow || sig(t) !== sig(b)) await sync(teamRef, t.demand, news, asked);
  });

  /** A contractor signs in with his WhatsApp number only: the phone writes conIn/{uid} { wa, at }. A number of the Contractors list
   *  waits (res "wait") until the office answers on the website (ans "ok" / "no"); allowed = this phone becomes his (status "contractor" lets it
   *  read only his own things). */
  const last10 = (n) => String(n || "").replace(/\D/g, "").slice(-10);
  const matIn = onDocumentWritten({ document: "teams/{team}/conIn/{uid}", region: "asia-south1" }, async (event) => {
    const a = event.data.after.exists ? event.data.after.data() : null; if (!a || (a.res && !(a.res === "wait" && a.ans))) return;
    const teamRef = db.doc(`teams/${event.params.team}`), uid = event.params.uid, say = (res, more) => event.data.after.ref.set({ wa: a.wa, at: a.at || 0, res, ...(more || {}) });
    const c = (await teamRef.collection("contractors").get()).docs.find((d) => last10(d.data().wa).length === 10 && last10(d.data().wa) === last10(a.wa));
    if (!c) return say("This number is not in our list. Ask the office to add it");
    if (!a.res) return say("wait", { name: c.data().n || "", back: !!c.data().uid });
    if (a.ans !== "ok") return say("The office did not allow this phone. Please call the office");
    const old = c.data().uid || "", now = Date.now(), members = teamRef.collection("members");
    const was = (await members.doc(uid).get()).data();
    if (was && was.status !== "contractor") return say("This phone is already signed in as staff");
    await members.doc(uid).set({ name: c.data().n || "", email: "", phone: c.data().wa || "", wa: c.data().wa || "", role: "member", status: "contractor", reportsTo: "", managers: [], joinedAt: now, lastSeen: now });
    if (old && old !== uid) {   // A new phone: his demands and cards move to it, the old one is signed out.
      const mine = (d) => ({ ...(d.by === old ? { by: uid } : {}), con: uid });
      for (const d of (await teamRef.collection("demands").where("con", "==", old).get()).docs) await d.ref.update(mine(d.data()));
      for (const d of (await teamRef.collection("tasks").where("mat", "==", true).where("con.uid", "==", old).get()).docs) {
        const t = d.data(); await d.ref.update({ "con.uid": uid, ...(t.toUid === old ? { toUid: uid, viewers: t.viewers.map((u) => (u === old ? uid : u)) } : {}), ...(t.fromUid === old ? { fromUid: uid } : {}) });
      }
      if (((await members.doc(old).get()).data() || {}).status === "contractor") await members.doc(old).delete();
    }
    await c.ref.update({ uid, joinedAt: now });
    return say("ok");
  });

  /** A contractor taken off the list: his phone is signed out (the website may not touch members). */
  const matOut = onDocumentDeleted({ document: "teams/{team}/contractors/{id}", region: "asia-south1", retry: true }, async (event) => {
    const uid = event.data.data().uid; if (!uid) return;
    const ref = db.doc(`teams/${event.params.team}/members/${uid}`);
    if (((await ref.get()).data() || {}).status === "contractor") await ref.delete();
  });

  return { matDemand, matNext, matIn, matOut };
};
Object.assign(module.exports, { split, missing, partStatus });
