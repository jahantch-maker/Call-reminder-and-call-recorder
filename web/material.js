/* Material (27 Dec, locks L31-L34): the left-menu page that watches every store demand, and the Contractors page an office person gets.
 * Read only plus notes and @: staff do every step on their phone, the cloud (functions/material.js) opens the next one.
 * D.demands = demands/{no} { no, house, needBy, by, byName, conName, test, refill, parts [{ sec, site, status, lines }] }
 * D.matTasks = the step tasks (mat: true) { demand, pi, partNo, mstep, lines, ticks, vendor, batches … }. */
(function () {
  "use strict";
  const RB = window.RB, D = RB.D, S = RB.S, esc = RB.esc;
  const STEP = { check: "Check and order", buy: "Buy", site: "Receive at site", verify: "Verify at site", bilty: "Receive bilty", match: "Match + GRN", recv: "Receive goods + GRN", pay: "Pay bilty", bill: "Bill + GRN", hand: "Hand over" };
  const ORDER = Object.keys(STEP), BAR = { check: 0, buy: 1, bilty: 2, pay: 2, site: 2, match: 3, recv: 3, bill: 3, verify: 3, hand: 4 };
  const GROUP = { check: "check", buy: "buy", bilty: "buy", pay: "buy", match: "come", recv: "come", site: "come", verify: "come", bill: "come", hand: "ready" };
  const isOpen = (t) => ["sent", "seen", "dated", "reopened"].includes(t.status), isDone = (t) => t.doneAt > 0 && ["done", "checked"].includes(t.status);
  const num = (n) => Number(n || 0).toLocaleString("en-US"), val = (t, k) => { const x = (t.ticks || {})[k]; return x ? x.value || "" : null; };
  const time = (t) => new Date(t).toLocaleTimeString("en-US", { hour: "numeric", minute: "2-digit" });
  const same = (a, b) => new Date(a).toDateString() === new Date(b).toDateString();
  const day = (t) => { const n = Date.now(); return same(t, n) ? "Today" : same(t, n - RB.DAY) ? "Yesterday" : same(t, n + RB.DAY) ? "Tomorrow" : RB.fmtDay(t); };
  const pl = (n, w) => num(n) + " " + w + (n === 1 ? "" : "s");
  RB.matStep = (t) => STEP[t.mstep] || "Material";

  /** One row for each part of each demand, with its steps oldest first and the step it waits on now. */
  function rows() {
    const now = Date.now(), by = {};
    D.matTasks.forEach((t) => (by[t.demand + "/" + t.pi] = by[t.demand + "/" + t.pi] || []).push(t));
    return D.demands.flatMap((d) => (d.parts || []).map((p, i) => {
      const ts = (by[d.id + "/" + i] || []).sort((a, b) => a.createdAt - b.createdAt), open = ts.filter(isOpen);
      // A late step first, else the first in the order of the work (what is being bought before what already waits for him).
      const late = (t) => t.due > 0 && t.due < now && !t.waitAt;
      const t = open.slice().sort((a, b) => late(b) - late(a) || ORDER.indexOf(a.mstep) - ORDER.indexOf(b.mstep))[0];
      const end = !t && (ts.length > 0 || ["collected", "received", "cancelled"].includes(p.status));
      const r = { key: d.id + "/" + i, no: d.id + "." + (i + 1), d, p, ts, t, end, group: end ? "end" : t ? GROUP[t.mstep] : "check", at: ts.reduce((n, x) => Math.max(n, x.doneAt || 0), d.at || 0),
        late: !!t && late(t), wait: !!t && t.waitAt > 0, today: !!t && !t.waitAt && t.due > now && same(t.due, now), more: open.length - 1 };
      r.tag = end ? (p.status === "cancelled" ? ["Cancelled", "n"] : [p.site ? "Received" : d.refill ? "In store" : "Collected", "g"]) : !t ? ["Sent", "b"] : r.late ? [lateBy(now - t.due), "r"] : r.wait ? ["Waiting" + (t.waitReason ? ": " + t.waitReason : ""), "y"] : t.mstep === "hand" ? ["Ready", "g"] : r.today ? ["Due today", "y"] : ["On time", "b"];
      return r;
    }));
  }
  const lateBy = (ms) => { const h = Math.round(ms / 3600000); return h < 24 ? Math.max(1, h) + "h late" : pl(Math.round(h / 24), "day") + " late"; };
  const place = (r) => (r.d.refill ? "Store (refill)" : r.d.house || "");
  const items = (p) => { const l = (p.lines || []).filter((x) => x.qty > 0); return l.length === 1 ? num(l[0].qty) + " " + (l[0].unit || "") + " " + [l[0].name, l[0].size].filter(Boolean).join(" ") : pl(l.length, "item"); };
  const linePic = (l) => { const u = l && RB.storePic ? RB.storePic(l.pic) : ""; return `<span class="md-pic">${u ? `<img src="${u}" alt="" loading="lazy">` : ""}</span>`; };
  const tag = (t, c) => `<span class="md-tag t-${c}">${esc(t)}</span>`;

  const SORT = {
    no: (r) => r.d.no * 1000 + Number(r.no.split(".").pop()), loc: (r) => place(r).toLowerCase(), by: (r) => (r.d.conName || r.d.byName || "").toLowerCase(),
    step: (r) => (r.t ? BAR[r.t.mstep] : r.end ? 9 : 0), who: (r) => (r.t ? r.t.toName || "" : "").toLowerCase(), due: (r) => (r.t ? r.t.due || 9e15 : 9e15 - r.at), st: (r) => (r.late ? 0 : r.today ? 1 : r.wait ? 2 : 3),
  };
  const CHIPS = [["all", "All active"], ["check", "Checking"], ["buy", "Buying"], ["come", "Coming"], ["ready", "Ready to collect"], ["end", "Finished"]];

  function list() {
    S.mdChip = S.mdChip || "all"; S.mdSort = S.mdSort || ["due", 1];
    const all = rows(), inChip = (r, c) => (c === "all" ? !r.end : r.group === c), chip = all.filter((r) => inChip(r, S.mdChip));
    const q = ((S.mdq || "") + " " + (S.q || "")).trim().toLowerCase();
    const text = (r) => [r.no, place(r), r.p.sec, r.d.conName, r.d.byName, ...(r.p.lines || []).map((l) => l.name + " " + (l.size || "")), ...r.ts.flatMap((t) => [t.toName, (t.vendor || {}).n, t.biltyNo, val(t, "biltyNo"), val(t, "grn"), ...(t.batches || []).map((b) => b.grn)])].filter(Boolean).join(" ").toLowerCase();
    const key = SORT[S.mdSort[0]];
    const l = chip.filter((r) => (!S.mdSt || r[S.mdSt]) && (!S.mdLoc || place(r) === S.mdLoc) && (!S.mdWho || (r.t && r.t.toUid === S.mdWho)) && (!q || q.split(/\s+/).every((w) => text(r).includes(w))))
      .sort((a, b) => { const x = key(a), y = key(b); return (x < y ? -1 : x > y ? 1 : SORT.no(a) - SORT.no(b)) * S.mdSort[1]; });
    const n = (k) => chip.filter((r) => r[k]).length, locs = Array.from(new Set(all.map(place))).sort((a, b) => a.localeCompare(b, "en", { numeric: true }));
    const who = {}; all.forEach((r) => r.t && (who[r.t.toUid] = r.t.toName));
    const st = (k, c, t) => `<button class="plst ${c} ${S.mdSt === k ? "on" : ""}" data-mtst="${k}" aria-pressed="${S.mdSt === k}"><b>${n(k)}</b>${t}</button>`;
    const sel = (k, first, o) => `<select data-mtsel="${k}" aria-label="${first}"><option value="">${first}</option>${o.map(([v, t]) => `<option value="${esc(v)}" ${S[k] === v ? "selected" : ""}>${esc(t)}</option>`).join("")}</select>`;
    const head = (k, t) => `<button data-mtsort="${k}" class="${S.mdSort[0] === k ? "on" : ""}">${t} ${S.mdSort[0] === k ? (S.mdSort[1] > 0 ? "▲" : "▼") : "⬍"}</button>`;
    const cut = S.mdAll ? l : l.slice(0, 100);
    return `<div class="card md-list"><div class="subhead"><h3>Material demands</h3><div class="sp"></div><span class="sub">New demands are sent from the phone</span></div>
      <div class="plseg">${CHIPS.map(([k, t]) => `<button data-mtchip="${k}" class="${S.mdChip === k ? "on" : ""}">${t} <b>${all.filter((r) => inChip(r, k)).length}</b></button>`).join("")}</div>
      <div class="plsts"><span class="sub">Show only</span>${st("today", "peach", "Due today")}${st("late", "red", "Late")}${st("wait", "yel", "Waiting")}<span class="sp"></span>${sel("mdLoc", "All locations", locs.map((x) => [x, x]))}${sel("mdWho", "Everyone", Object.entries(who).sort((a, b) => String(a[1]).localeCompare(b[1])))}</div>
      <label class="plsearch"><span>⌕</span><input id="mtq" placeholder="Search demand number, item, location, vendor or GRN number" value="${esc(S.mdq || "")}" autocomplete="off"></label>
      <div class="mtr h">${head("no", "Demand")}${head("loc", "Location")}${head("by", "Raised by")}${head("step", "Step now")}${head("who", "Now with")}${head("due", S.mdChip === "end" ? "Finished" : "Due")}${head("st", "Status")}</div>
      ${cut.map(row).join("") || `<div class="muted" style="padding:16px 4px">${all.length ? "No demand matches this." : "No demands yet. They come here the moment one is sent from a phone."}</div>`}
      ${l.length > cut.length ? `<button class="btnt" data-mtall="1">Show all ${num(l.length)}</button>` : `<div class="sub" style="padding:8px 8px 0">Showing ${num(l.length)} of ${num(chip.length)} · click a row to open it</div>`}</div>`;
  }

  function row(r) {
    const { d, p, t } = r, op = S.mdOpen === r.key, at = t ? BAR[t.mstep] : r.end ? 5 : 0;
    return `<div class="mtr ${r.late ? "late" : r.wait ? "wait" : ""} ${op ? "op" : ""}" data-mtrow="${esc(r.key)}" role="button" tabindex="0" aria-expanded="${op}">
      <div class="md-dm">${linePic((p.lines || [])[0])}<div><b>${esc(r.no)} · ${esc(p.sec)}</b><small>${esc(items(p))}</small></div></div>
      <div>📍 <b>${esc(place(r))}</b>${d.test ? " " + tag("TEST", "y") : ""}${t && t.urgent ? " " + tag("Urgent", "r") : ""}</div><div>${esc(d.conName || d.byName || "")}<small>${esc(d.by === d.con || !d.conName ? "" : "sent by " + (d.byName || ""))}</small></div>
      <div><div class="bars" aria-hidden="true">${[0, 1, 2, 3, 4].map((i) => `<i class="${i < at ? "d" : i === at ? "n" : ""}"></i>`).join("")}</div>${t ? esc(STEP[t.mstep]) + (r.more > 0 ? ` <span class="sub">+${r.more} more</span>` : "") : r.end ? "Finished" : "Sent"}</div>
      <div>${t ? `<b>${esc(t.toName || "")}</b><small>${esc(t.role || "")}</small>` : ""}</div><div>${t && t.due ? esc(day(t.due)) + "<small>" + time(t.due) + "</small>" : r.end ? esc(day(r.at)) : ""}</div><div>${tag(...r.tag)}</div></div>${op ? open(r) : ""}`;
  }

  /** The opened row: what was asked, in stock, bought and came, its papers, and every step with who and when. */
  function open(r) {
    const { d, p, ts } = r, chk = ts.find((t) => t.mstep === "check"), came = {}, stock = {};
    (p.lines || []).forEach((l, k) => {
      stock[k] = chk && !d.refill ? Math.min(Number(val(chk, "L" + k)) || 0, l.qty) : 0; came[k] = 0;
      ts.filter((t) => ["recv", "match", "site"].includes(t.mstep)).forEach((t) => { (t.batches || []).forEach((b) => (b.q || []).forEach((g) => g.k === k && (came[k] += g.qty))); if (isDone(t)) came[k] += Number(val(t, "L" + k)) || 0; });
    });
    const bought = (k, l) => (chk && (isDone(chk) || val(chk, "sent") !== null) ? Math.max(0, l.qty - stock[k]) : 0);
    const cell = (n) => (n > 0 ? num(n) : "");
    const its = (p.lines || []).map((l, k) => { const b = bought(k, l), short = came[k] < b && came[k] > 0;
      return `<div class="itb">${linePic(l)}<b>${esc([l.name, l.size].filter(Boolean).join(" "))}<small>${esc(l.unit || "")}</small></b><span>${l.qty ? num(l.qty) : "cancelled"}</span><span>${cell(stock[k])}</span><span>${cell(b)}</span><span>${short ? `<b class="md-red">${num(came[k])}</b>` : cell(came[k])}</span></div>`; }).join("");
    const left = (p.lines || []).reduce((n, l, k) => n + (came[k] > 0 || ts.some((t) => (t.batches || []).length) ? Math.max(0, bought(k, l) - came[k]) : 0), 0), shut = ts.find((t) => t.restClosed);
    const uniq = (l) => Array.from(new Set(l.filter(Boolean))), vend = uniq(ts.map((t) => (t.vendor || {}).n)), grn = uniq(ts.flatMap((t) => [val(t, "grn"), ...(t.batches || []).map((b) => b.grn)]));
    const chips = vend.map((v) => tag(v, "n")).concat(uniq(ts.map((t) => t.biltyNo || val(t, "biltyNo"))).map((v) => tag("Bilty " + v, "n")), uniq(ts.map((t) => t.amount)).map((v) => tag("Bilty Rs " + num(v), "n")), grn.map((v) => tag("GRN " + v, "n")),
      left && !shut ? [tag(num(left) + " still to come", "r")] : [], shut ? [tag("The rest is not coming: " + shut.restClosed, "r")] : []).join("");
    const photos = RB.pf.msgs(ts).filter((m) => m.kind === "photo" && !/^in:|^ver$/.test(m.checkLine || ""));
    const li = (c, i, t, s) => `<div class="mtv ${c}"><i>${i}</i><b>${t}</b><small>${s}</small></div>`;
    const took = (t) => { const m = Math.round((t.doneAt - t.createdAt) / 60000); return m < 60 ? m + "m" : m < 2880 ? Math.floor(m / 60) + "h" + (m % 60 ? " " + (m % 60) + "m" : "") : Math.round(m / 1440) + " days"; };
    const steps = li("", "✓", "Demand sent", esc(d.byName || "") + " · " + esc(day(d.at) + ", " + time(d.at))) + ts.map((t) => {
      const n = STEP[t.mstep], who = esc(t.toName || "");
      if (isDone(t)) return li("", "✓", n, `${who} · ${esc(day(t.doneAt))}, ${time(t.doneAt)} · ${took(t)}`);
      if (t.status === "returned") return li("x", "✗", n + " · not correct", `${who}${t.reason ? " · “" + esc(t.reason) + "”" : ""}`);
      if (t.status === "cancelled") return li("w", "", n + " · closed", "Nothing was left on it");
      return li("n", "•", n + (t.waitAt ? " · waiting" : ""), `${who} · ${t.waitAt ? esc(t.waitReason || "") + (t.waitUntil ? " · comes " + esc(day(t.waitUntil)) : "") : t.due ? "due " + esc(day(t.due)) + ", " + time(t.due) : ""}`);
    }).join("") + (r.t && r.t.mstep !== "hand" && !d.refill && !p.site && !ts.some((t) => t.mstep === "hand") ? li("w", "", "Hand over", esc(d.conName || "He") + " collects from the store") : "");
    return `<div class="opn"><div><h5>Items</h5><div class="itb h"><span></span><span></span><span>Asked</span><span>In stock</span><span>Bought</span><span>Came</span></div>${its}
        ${chips ? `<div class="md-ch">${chips}</div>` : ""}${d.note ? `<div class="md-note">“${esc(d.note)}”</div>` : ""}
        ${photos.length ? `<div class="md-ch">${photos.map((m) => RB.pf.photo(m)).join("")}</div>` : ""}
        <div class="md-ch"><button class="btnt" data-mttl="1">${S.mdTl ? "Close Timeline" : "Open Timeline"}</button>${(d.parts || []).length > 1 ? `<button class="btnt" data-mtwhole="${esc(d.id)}">Whole demand ${esc(d.id)}</button>` : ""}${RB.isOwner() ? `<button class="btnt md-red" data-mtdel="${esc(d.id)}">${d.test ? "Delete test demand" : "Delete demand"}</button>` : ""}</div></div>
      <div><h5>Steps</h5>${steps}</div>
      ${S.mdTl ? `<div class="md-tl"><h5>Timeline</h5>${ts.length ? RB.pf.timeline(ts, true) : '<div class="muted">Nothing on the Timeline yet.</div>'}</div>` : ""}
      ${r.t ? `<div class="md-tl">${RB.pf.noteBox(STEP[r.t.mstep])}</div>` : ""}</div>`;
  }

  RB.sections.material = {
    tabs: () => [["demands", "Demands"]],
    render: () => ({ title: "Material", sub: "Watch every demand · notes and @ only, staff work on their phone", html: list() }),
    bind(root) {
      const on = (sel, fn) => root.querySelectorAll(sel).forEach((e) => { e.onclick = () => fn(e); });
      on("[data-mtchip]", (e) => { S.mdChip = e.dataset.mtchip; S.mdSt = ""; S.mdAll = false; RB.render(); });
      on("[data-mtst]", (e) => { S.mdSt = S.mdSt === e.dataset.mtst ? "" : e.dataset.mtst; RB.render(); });
      on("[data-mtsort]", (e) => { const k = e.dataset.mtsort; S.mdSort = [k, S.mdSort[0] === k ? -S.mdSort[1] : 1]; RB.render(); });
      on("[data-mtall]", () => { S.mdAll = true; RB.render(); });
      root.querySelectorAll("[data-mtsel]").forEach((e) => (e.onchange = () => { S[e.dataset.mtsel] = e.value; RB.render(); }));
      root.querySelectorAll("[data-mtrow]").forEach((e) => { const f = () => { S.mdOpen = S.mdOpen === e.dataset.mtrow ? null : e.dataset.mtrow; S.mdTl = false; S.pfDraft = ""; S.pfPicked = []; RB.render(); }; e.onclick = f; e.onkeydown = (ev) => { if (ev.key === "Enter" || ev.key === " ") { ev.preventDefault(); f(); } }; });
      on("[data-mttl]", () => { S.mdTl = !S.mdTl; RB.render(); });
      on("[data-mtwhole]", (e) => { S.mdq = e.dataset.mtwhole + "."; S.mdSt = S.mdLoc = S.mdWho = ""; RB.render(); });
      on("[data-mtdel]", (e) => RB.confirm(`Delete demand ${esc(e.dataset.mtdel)}? All its cards, Timelines and photos go too, also from every team member's phone. This cannot be undone.`, "Delete", () => { S.mdOpen = null; return RB.Store.del("demands", e.dataset.mtdel); }, true));
      const q = root.querySelector("#mtq"); q.oninput = () => { S.mdq = q.value; RB.render(); };
      const r = S.mdOpen && rows().find((x) => x.key === S.mdOpen); if (!r) return;
      RB.pf.bind(root, r.t, "Demand " + r.no + " · " + (r.t ? STEP[r.t.mstep] : "") + " · " + r.p.sec);
      RB.pf.load(r.ts);
    },
  };

  // ------------------------------------------------------------------ Contractors: the same list on this page (an office person) and in Settings › Material (owner)
  RB.conWaiting = () => (D.conIn || []).filter((c) => c.res === "wait");
  const av = (n, i) => `<span class="md-av" style="background:${["#CFE3D6", "#D8D3F2", "#F6D9B8", "#CBDDEA", "#F2CFCB"][i % 5]}">${esc((n || "?")[0].toUpperCase())}</span>`;
  RB.matAv = av;
  const last10 = (v) => String(v || "").replace(/\D/g, "").slice(-10);
  RB.matFind = (ph) => `<label class="fsr"><span>⌕</span><input id="mtf" placeholder="${ph}" value="${esc(S.mdf || "")}" autocomplete="off"></label>`;
  RB.contractorsHtml = () => {
    const q = (S.mdf || "").toLowerCase(), l = D.contractors.filter((c) => !q || [c.n, c.wa, RB.phoneShow(c.wa), ...(c.locs || [])].join(" ").toLowerCase().includes(q)).sort((a, b) => a.n.localeCompare(b.n));
    const ask = RB.conWaiting().map((c) => `<div class="md-ask"><div><b>${esc(c.name || "Contractor")} wants to sign in</b><small>${esc(RB.phoneShow(c.wa))} · ${esc(day(c.at))}, ${time(c.at)}${c.back ? " · he is already on another phone; Allow moves him to this one" : ""}</small><small>Call this number and ask if it is really him.</small></div><button class="btnt" data-conno="${esc(c.id)}">Not him</button><button class="btnp" data-conok="${esc(c.id)}">Allow</button></div>`).join("");
    return `<div class="card st-card">${ask}<div class="bar2"><h3>Contractors</h3>${RB.stInfo("The people who may send demands from their phone. Add his name, his WhatsApp number and his locations. On his phone he opens RB360, taps “I am a contractor” and types the same number; then he shows here with Allow and Not him. After Allow he sees only his own demands and cards, never this website. Example: Aslam, 0300 0000011, locations 19A and TRS.")}${RB.matFind("Search name, number or location")}<span class="sp"></span><button class="btnp" id="conadd">＋ Add contractor</button></div>
      ${l.map((c, i) => `<div class="pr2 con">${av(c.n, i)}<div><b>${esc(c.n)}</b><small>Contractor</small></div><a class="md-wa" href="https://wa.me/${esc(waNo(c.wa))}" target="_blank" rel="noopener"><b>WA</b> ${esc(RB.phoneShow(c.wa))}</a><div class="chs">${(c.locs || []).map((x) => `<span>📍 ${esc(x)}</span>`).join("") || '<span class="md-red">No location yet</span>'}</div><div>${c.uid ? tag("App connected", "g") : tag("Not joined yet", "y")}</div><button class="btnt" data-conedit="${esc(c.id)}">✎ Edit</button></div>`).join("") || `<div class="muted">${D.contractors.length ? "Nobody matches." : "No contractors yet. Add the first one."}</div>`}</div>`;
  };
  const waNo = (v) => { const d = String(v || "").replace(/\D/g, ""); return /^0/.test(d) ? "92" + d.slice(1) : d; };
  RB.waNo = waNo;
  function edit(c) {
    const locs = ((D.store || RB.storeDefault() || {}).houses || []);
    RB.form(c ? "Edit contractor" : "Add contractor", [{ k: "n", label: "NAME", value: c ? c.n : "" }, { k: "wa", label: "WHATSAPP NUMBER", type: "phone", value: c ? c.wa : "" },
      { k: "locs", label: "HIS LOCATIONS", type: "chips", options: Array.from(new Set(locs.concat((c && c.locs) || []))), value: (c && c.locs) || [], hint: locs.length ? "He can send demands only for the ticked ones." : "No locations yet. The owner adds them in Settings › Material › Locations." }], "Save", async (v) => {
      const n = v.n.trim().replace(/\s+/g, " ");
      if (!n) return "Type his name.";
      if (!v.wa) return "Type his full WhatsApp number, 10 digits after +92.";
      const twin = D.contractors.find((x) => (!c || x.id !== c.id) && last10(x.wa) === last10(v.wa));
      if (twin) return "This number is already with " + twin.n + ".";
      await RB.Store.put("contractors", c ? c.id : RB.id(), { n, wa: v.wa, locs: v.locs }, true);
      RB.log("Contractor " + n + (c ? " changed" : " added"));
    }, c ? '<button type="button" class="link md-red" id="condel">Remove this contractor</button>' : "");
    const del = document.getElementById("condel");
    if (del) del.onclick = () => RB.confirm(`Remove ${esc(c.n)}?${c.uid ? " His phone is signed out." : ""} His old demands stay.`, "Remove", async () => { await RB.Store.del("contractors", c.id); RB.log("Contractor " + c.n + " removed"); }, true);
  }
  RB.matFindBind = (root) => { const f = root.querySelector("#mtf"); if (f) f.oninput = () => { S.mdf = f.value; RB.render(); }; };
  RB.contractorsBind = (root) => {
    const by = (id) => D.contractors.find((c) => c.id === id);
    root.querySelector("#conadd").onclick = () => edit(null);
    root.querySelectorAll("[data-conedit]").forEach((b) => (b.onclick = () => edit(by(b.dataset.conedit))));
    const answer = (id, ans) => { const c = D.conIn.find((x) => x.id === id); if (!c) return; if (RB.DEMO) { c.res = ans; return RB.render(); } c.res = ""; RB.fire(RB.tref().collection("conIn").doc(id).update({ ans })); RB.log(`Contractor sign-in ${ans === "ok" ? "allowed" : "refused"}: ${c.name || ""} ${c.wa}`); RB.render(); };
    root.querySelectorAll("[data-conok]").forEach((b) => (b.onclick = () => answer(b.dataset.conok, "ok")));
    root.querySelectorAll("[data-conno]").forEach((b) => (b.onclick = () => answer(b.dataset.conno, "no")));
    RB.matFindBind(root);
  };
  RB.sections.contractors = {
    tabs: () => [["list", "Contractors"]],
    render: () => ({ title: "Contractors", sub: "Who may send demands, and for which locations", html: RB.contractorsHtml() }),
    bind(root) { root.querySelectorAll("[data-info]").forEach((b) => (b.onclick = (ev) => { ev.stopPropagation(); RB.infoPop(b); })); RB.contractorsBind(root); },
  };
})();
