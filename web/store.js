/* Settings › Material (27 Dec, L31): Items, Locations, Vendors, Contractors, Steps and people. Owner only.
 * config/store { houses [location names], depts [{ id, n, ur, c, pic, secs [{ id, n, ur, pic, items [{ id, n, ur, u, s [sizes], site, pic }] }] }] }
 * and storePics/{id} { b } for pictures added here. Until the first change, storeitems/default.json is what the phones show.
 * vendors/{id} { n, wa, city "local"/"other", sells [section names], isNew }, config/storeFlow { who, time, … } (functions/material.js). */
(function () {
  "use strict";
  const RB = window.RB, D = RB.D, S = RB.S, esc = RB.esc;
  const COLOURS = ["#f3ead9", "#dff3e4", "#fde4e4", "#dfeafc", "#f1e9dc", "#e6e9f0"], UNITS = ["pieces", "lengths", "bags", "kg", "coils", "feet"];
  let def = null, asked = false;
  const pics = {}; // pictures added here, by id: a data address, or null while it is read
  const now = () => D.store || def;
  const copy = () => JSON.parse(JSON.stringify(now()));
  const save = (m, note) => { RB.Store.saveConfig("store", m); D.store = m; RB.log("Material: " + note); RB.stSaved(); };
  const count = (x) => x.secs.reduce((k, s) => k + s.items.length, 0);
  const cmp = (a, b) => a.localeCompare(b, "en", { numeric: true });

  function load() {
    if (now() || asked) return;
    asked = true; fetch("storeitems/default.json").then((r) => r.json()).then((j) => { def = j; RB.soft(); }).catch(() => { asked = false; RB.toast("Couldn't read the list. Check the internet and open this page again."); });
  }
  RB.storeDefault = () => { load(); return def; };
  function src(k) {
    if (!k) return "";
    if (!k.startsWith("c_")) return "storeitems/" + encodeURIComponent(k) + ".webp";
    if (pics[k] === undefined && !RB.DEMO) {
      pics[k] = null;
      RB.tref().collection("storePics").doc(k).get().then((d) => { if (d.exists) { pics[k] = "data:image/jpeg;base64," + d.data().b.toBase64(); RB.soft(); } }).catch(() => { delete pics[k]; });
    }
    return pics[k] || "";
  }
  RB.storePic = src;
  const pic = (k) => { const u = src(k); return u ? `<img src="${u}" alt="" loading="lazy">` : ""; };

  // ------------------------------------------------------------------ pages
  const TABS = [["items", "Items", () => now().depts.reduce((n, x) => n + count(x), 0)], ["locs", "Locations", () => now().houses.length], ["vendors", "Vendors", () => D.vendors.length], ["cons", "Contractors", () => D.contractors.length], ["steps", "Steps and people", () => ""]];
  RB.storeHtml = () => {
    if (!now()) { load(); return '<div class="card st-card"><div class="muted">Loading…</div></div>'; }
    const tab = TABS.some((t) => t[0] === S.stoTab) ? S.stoTab : "items";
    const red = { cons: RB.conWaiting().length, vendors: D.vendors.filter((v) => v.isNew).length };
    return `<div class="stt" role="tablist">${TABS.map(([k, t, n]) => `<button role="tab" aria-selected="${k === tab}" class="${k === tab ? "on" : ""}" data-stotab="${k}">${t}<b>${n()}</b>${red[k] ? `<i>${red[k]}</i>` : ""}</button>`).join("")}</div>` + { items, locs, vendors, cons: RB.contractorsHtml, steps }[tab]();
  };

  function items() {
    const m = now(), d = m.depts.find((x) => x.id === S.stoDept) || m.depts[0], di = m.depts.indexOf(d), s = d && (d.secs.find((x) => x.id === S.stoSec) || d.secs[0]), si = s ? d.secs.indexOf(s) : -1;
    const q = (S.mdf || "").toLowerCase().trim();
    const card = (i, at, where) => `<button class="icd" data-stoitem="${at}"><span class="p">${pic(i.pic) || "＋ picture"}</span><b>${esc(i.n)}</b>${i.ur ? `<span class="mtu" lang="ur">${esc(i.ur)}</span>` : ""}<small>${where ? esc(where) + " · " : ""}${esc(i.u)}${(i.s || []).length ? " · " + i.s.length + (i.s.length === 1 ? " size" : " sizes") : ""}${i.site ? " · to site" : ""}</small></button>`;
    const found = q ? m.depts.flatMap((x, a) => x.secs.flatMap((y, b) => y.items.map((i, c) => [i, a + "." + b + "." + c, y.n]))).filter(([i, , w]) => (i.n + " " + i.ur + " " + w).toLowerCase().includes(q)) : null;
    return `<div class="card st-card"><div class="bar2"><h3>Items</h3>${RB.stInfo("The material a contractor sees in “New demand” on his phone: departments, then sections, then items. Click an item to change its name, picture, sizes or unit. Every change is saved at once and reaches the phones in a few seconds. Demands already sent never change. A section with no item does not show on the phone.")}${RB.matFind("Find an item")}</div>
      ${found ? `<div class="icg">${found.slice(0, 60).map((f) => card(...f)).join("") || '<div class="muted">No item with this name.</div>'}</div>` : `<div class="dps">${m.depts.map((x) => `<button class="dp ${x === d ? "on" : ""}" style="background:${esc(x.c || COLOURS[0])}" data-stodept="${esc(x.id)}">${esc(x.n)}<small>${count(x)} items</small>${pic(x.pic)}</button>`).join("")}<button class="dp add" data-stonew="">＋ New</button></div>
      ${!d ? "" : `<div class="mdtwo"><div class="scs">${d.secs.map((x) => `<button class="${x === s ? "on" : ""}" data-stosec="${esc(x.id)}">${pic(x.pic)}<b>${esc(x.n)}</b><span>${x.items.length}</span></button>`).join("")}<button class="add" data-stonew="${di}">＋ Section</button><button class="add" data-stoedit="${di}">✎ Edit ${esc(d.n)}</button></div>
        <div>${!s ? '<div class="muted">Add a section first, for example PPRC.</div>' : `<div class="bar2"><h3>${esc(s.n)} <span class="mtu" lang="ur">${esc(s.ur || "")}</span></h3><button class="btnt" data-stoedit="${di}.${si}">✎ Edit section</button></div>
        <div class="icg">${s.items.map((i, c) => card(i, `${di}.${si}.${c}`)).join("")}<button class="icd add" data-stonew="${di}.${si}">＋ Add item</button></div>`}</div></div>`}`}
      <div class="foot"><a href="storeitems/credits.txt" target="_blank" rel="noopener">Where the pictures come from</a></div></div>`;
  }

  function locs() {
    const open = (h) => new Set(D.matTasks.filter((t) => t.house === h && ["sent", "seen", "dated", "reopened"].includes(t.status)).map((t) => t.demand)).size;
    return `<div class="card st-card"><div class="bar2"><h3>Locations</h3>${RB.stInfo("The places a demand can be sent for: houses, a school, a housing society, anything. A contractor sees only his own locations (set in Contractors); office people see all. Type the name the way he knows it. Example: 19A. Removing one only takes it off the list; demands already sent keep it.")}<span class="sp"></span><button class="btnp" id="locadd">＋ Add location</button></div>
      <div class="icg lc">${now().houses.map((h, i) => { const c = D.contractors.filter((x) => (x.locs || []).includes(h)).map((x) => x.n), n = open(h); return `<button class="icd" data-locedit="${i}"><b>📍 ${esc(h)}</b><small>${c.length ? "Contractor: " + esc(c.join(", ")) : "No contractor yet"}</small><small>${n ? n + (n === 1 ? " open demand" : " open demands") : "No open demands"}</small></button>`; }).join("") || '<div class="muted">No locations yet. Add at least one, or no demand can be sent.</div>'}</div></div>`;
  }

  function vendors() {
    const q = (S.mdf || "").toLowerCase(), l = D.vendors.filter((v) => !q || [v.n, v.wa, RB.phoneShow(v.wa), ...(v.sells || [])].join(" ").toLowerCase().includes(q)).sort((a, b) => !!b.isNew - !!a.isNew || a.n.localeCompare(b.n));
    return `<div class="card st-card"><div class="bar2"><h3>Vendors</h3>${RB.stInfo("Who sells what. When the store manager or purchaser taps WhatsApp or Call on a card, the vendors of that section come first. A vendor somebody types on the phone joins this list marked New: check his name and number, then press Looks right. Example: Vendor A, local, sells PPRC and PVC.")}${RB.matFind("Search name, number or what they sell")}<span class="sp"></span><button class="btnp" id="venadd">＋ Add vendor</button></div>
      ${l.map((v, i) => `<div class="pr2 ven">${RB.matAv(v.n, i)}<div><b>${esc(v.n)}</b>${v.isNew ? ' <span class="md-tag t-y">New · check it</span>' : ""}<small>${v.city === "other" ? "Other city" : "Local"}</small></div>${v.wa ? `<a class="md-wa" href="https://wa.me/${esc(RB.waNo(v.wa))}" target="_blank" rel="noopener"><b>WA</b> ${esc(RB.phoneShow(v.wa))}</a>` : "<span>No number</span>"}<div class="chs">${(v.sells || []).map((x) => `<span>${esc(x)}</span>`).join("")}</div><div class="bt">${v.isNew ? `<button class="btnp" data-venok="${esc(v.id)}">✓ Looks right</button>` : ""}<button class="btnt" data-venedit="${esc(v.id)}">✎ Edit</button></div></div>`).join("") || `<div class="muted">${D.vendors.length ? "Nobody matches." : "No vendors yet. Add the first one."}</div>`}</div>`;
  }

  // Same steps, people and times as functions/material.js STEPS.
  const STEPS = [
    ["check", "Check and order", "Is it in the store? If not, order it", "Store manager", "h3", []],
    ["buy", "Buy", "Sent by the store manager", "Purchaser", "d1", [["bill", "Bill photo (other city)", true, "On: a purchase from another city needs a photo of the vendor's bill before Done."], ["bilty", "Bilty photo (other city)", true, "On: a purchase from another city needs a photo of the bilty before Done. The bilty number is always asked."]]],
    ["site", "Receive at site", "Goods that go straight to the site", null, "h4", [["sitePhoto", "Photo of the goods", true, "On: the contractor takes one photo of the goods before Done."]]],
    ["verify", "Verify at site", "Did the goods really arrive?", "Admin", "h3", [["grnWaits", "GRN waits for this", false, "On: the store manager can close Bill + GRN only after the admin verified the goods at the site. Off: he can make the GRN before."]]],
    ["bilty", "Receive bilty", "Types the bilty amount", "Admin", "d1", []],
    ["pay", "Pay bilty", "Sees the amount, pays, taps Done", "Cashier", "d1", []],
    ["recv", "Receive goods + GRN", "Counts, matches the bill, paper GRN", "Store manager", "d1", [["grnNo", "GRN number", true, "On: he types the number of the paper GRN. Off: he only ticks that it is made."]]],
    ["hand", "Hand over", "Contractor collects from the store", "Store manager", "d2", [["slipNo", "Paper slip number", false, "On: he types the number of the paper slip."], ["slipPhoto", "Photo of signed slip", false, "On: he takes a photo of the slip the contractor signed."]]],
  ];
  const TIMES = [1, 2, 3, 4, 6, 8].map((n) => ["h" + n, n + (n === 1 ? " hour" : " hours")]).concat([1, 2, 3, 4, 5, 7].map((n) => ["d" + n, n + (n === 1 ? " day" : " days")]));
  const flow = () => D.storeFlow || {};
  const staff = () => D.members.filter((m) => m.status === "active").sort((a, b) => (a.name || "").localeCompare(b.name || ""));
  /** The people the store manager can send a purchase to: the ones ticked, else whoever holds (or covers) the designation. The phone's MatFlow.buyers does the same. */
  const buyers = () => { const l = [].concat((flow().who || {}).buy || "Purchaser"), s = staff(), hit = (f) => { const r = s.filter(f); return r.length ? r : null; }; return hit((m) => l.includes(m.uid)) || hit((m) => l.includes(m.designation)) || s.filter((m) => (m.also || []).some((a) => l.includes(a))); };
  function steps() {
    const f = flow(), des = RB.desigList().map((d) => d.name);
    const who = (k, d) => {
      if (k === "buy") { const l = buyers(); return `<div class="mdby">${l.map((m) => `<span>${esc(m.name)}</span>`).join("") || '<span class="no1">Nobody chosen</span>'}<button class="btnt" data-flbuy>${l.length ? "✎ Change" : "＋ Choose people"}</button></div>`; }
      const v = (f.who || {})[k] || d, list = [].concat(v), cur = Array.isArray(v) ? "u:" + v[0] : "d:" + v;
      const none = !staff().some((m) => list.includes(m.uid) || list.includes(m.designation) || (m.also || []).some((a) => list.includes(a)));
      const o = (val, t) => `<option value="${esc(val)}" ${cur === val ? "selected" : ""}>${esc(t)}</option>`;
      return `<select data-flwho="${k}" aria-label="Who gets it" class="${none ? "no1" : ""}">${none && Array.isArray(v) ? o("u:" + v[0], "Nobody chosen") : ""}<optgroup label="Designation">${Array.from(new Set(des.concat(Array.isArray(v) ? [] : v))).sort().map((n) => o("d:" + n, n + (staff().some((m) => m.designation === n || (m.also || []).includes(n)) ? "" : " (nobody)"))).join("")}</optgroup><optgroup label="One person">${staff().map((m) => o("u:" + m.uid, m.name)).join("")}</optgroup></select>`;
    };
    return `<div class="card st-card"><div class="pr2 sp6 h"><span></span><span>Task</span><span>Who gets it${RB.stInfo("The person whose phone gets this step. A designation: whoever holds it (or covers it) gets the step, so it follows the seat when somebody changes. One person: always him. If nobody holds it, the box is red and the step comes to the owner with a warning. Buy: choose one or more people; the store manager taps “To purchaser” on his phone, sees only these people and picks one. Example: Bilal and Hamza.")}</span><span>Time${RB.stInfo("How long he has. Hours and days count only in his own duty hours; off days and holidays are skipped. Example: 3 hours, given at 8 PM when duty ends at 9 PM, is due at 1 PM the next day.")}</span><span>He must fill in${RB.stInfo("On: he can't press Done before it is filled in. Each one has its own ⓘ.")}</span></div>
      ${STEPS.map(([k, t, d, w, tm, ex], i) => `<div class="pr2 sp6"><span class="no">${i + 1}</span><div><b>${t}</b><small>${d}</small></div>${w ? who(k, w) : "<b>The contractor</b>"}<select data-fltime="${k}" aria-label="Time for ${t}">${TIMES.map(([v, l]) => `<option value="${v}" ${((f.time || {})[k] || tm) === v ? "selected" : ""}>${l}</option>`).join("")}</select><div class="ex">${ex.map(([id, l, on, inf]) => { const v = f[id] === undefined ? on : f[id]; return `<div><button class="sw ${v ? "on" : ""}" role="switch" aria-checked="${!!v}" aria-label="${l}" data-flsw="${id}"></button>${l}${RB.stInfo(inf)}</div>`; }).join("") || `<span class="sub">${k === "bilty" ? "Bilty amount, always" : "Nothing extra"}</span>`}</div></div>`).join("")}
      ${RB.stField("Extra line on the WhatsApp order", "This line is added at the end of every order the phone types for a vendor on WhatsApp. Leave it empty for none. Example: Please send the bill with the goods.", `<input id="flwa" class="md-wide" maxlength="160" value="${esc(f.waText || "")}" placeholder="None" aria-label="Extra line on the WhatsApp order">`)}</div>`;
  }

  // ------------------------------------------------------------------ the form at the right: an item, a section or a department
  /** "0.2.1" = department 0, section 2, item 1: the row itself and the list it is in. */
  const find = (m, at) => { const p = at === "" ? [] : at.split(".").map(Number); let list = m.depts, x = list[p[0]]; if (p.length > 1) { list = x.secs; x = list[p[1]]; } if (p.length > 2) { list = x.items; x = list[p[2]]; } return { x, list, i: p[p.length - 1], what: ["department", "section", "item"][p.length - 1] }; };
  function drawer(at, fresh) {
    const parts = at === "" ? 0 : at.split(".").length, what = ["department", "section", "item"][fresh ? parts : parts - 1], up = fresh ? at : at.split(".").slice(0, -1).join(".");
    const old = fresh ? null : find(now(), at).x, x = old ? JSON.parse(JSON.stringify(old)) : what === "item" ? { id: RB.id(), n: "", ur: "", u: "pieces", s: [], site: false, pic: "" } : what === "section" ? { id: RB.id(), n: "", ur: "", pic: "", items: [] } : { id: RB.id(), n: "", ur: "", c: COLOURS[now().depts.length % COLOURS.length], pic: "", secs: [] };
    const sec = what === "item" ? find(now(), up).x : null, m = document.getElementById("modal"), sells = sec ? D.vendors.filter((v) => (v.sells || []).includes(sec.n)).map((v) => v.n) : [];
    const fl = (l, h, inf) => `<div class="fl"><div class="lb">${l}${RB.stInfo(inf)}</div>${h}</div>`;
    const draw = () => {
      m.innerHTML = `<div class="back drb"><div class="dlg drw" role="dialog" aria-label="${esc(x.n || "New " + what)}"><h3>${esc(old ? old.n : "New " + what)}<button id="cn" aria-label="Close">✕</button></h3>
        <div class="fl pc2"><span class="p">${pic(x.pic)}</span><div><button class="btnt" id="dpic">📷 ${x.pic ? "Change picture" : "Add picture"}</button>${what === "item" ? '<div class="sub">One picture for all sizes</div>' : ""}</div></div>
        ${fl("Name", `<input id="dn" maxlength="60" value="${esc(x.n)}" aria-label="Name">`, what === "item" ? "The name in English. Start it with the section's name if you like: inside the PPRC section “PPRC elbow” shows as just “Elbow”, and in Search as “PPRC elbow”." : "")}
        ${fl("Urdu name", `<input id="dur" class="ur" dir="rtl" lang="ur" maxlength="60" value="${esc(x.ur || "")}" aria-label="Urdu name">`)}
        ${what !== "item" ? "" : fl("Counted in", `<div class="chs">${UNITS.concat(UNITS.includes(x.u) ? [] : [x.u]).map((u) => `<button class="${u === x.u ? "on" : ""}" data-du="${esc(u)}">${esc(u)}</button>`).join("")}<input id="duo" maxlength="14" placeholder="＋ Other" aria-label="Other unit"></div>`, "What it is counted in. It shows next to the number. Examples: bags, trolleys, pieces, kg, lengths.")
          + fl("Sizes", `<div class="chs">${x.s.map((z, i) => `<span>${esc(z)} <button data-dsx="${i}" aria-label="Remove ${esc(z)}">×</button></span>`).join("")}<input id="dsz" maxlength="30" placeholder="＋ Size, then Enter" aria-label="Add a size"></div>`, "Each size is its own row with − and + on the phone. No sizes = one row. Example: 20 mm, 25 mm, 32 mm. You can paste many with a comma between them.")
          + fl("Where does it go?", `<div class="sgw"><button class="${x.site ? "on" : ""}" data-dsite="1">To the site</button><button class="${x.site ? "" : "on"}" data-dsite="">To the store</button></div>`, "To the site: the goods go straight to the contractor's site and he receives them there. To the store: he collects them from the store. The store manager can change it on his card. Example: sand and cement to the site, elbows to the store.")
          + fl("Vendors", `<div class="chs"><span>${sells.length ? "Everyone who sells " + esc(sec.n) + ": " + esc(sells.join(", ")) : "Nobody sells " + esc(sec.n) + " yet"}</span><button class="a" id="dven">Change</button></div>`, "Vendors are set for the whole section, in the Vendors tab: open a vendor and tick what he sells.")}
        <div class="err" id="derr"></div><div class="ft"><button class="btnp" id="dsave">Save</button>${old ? `<button class="btnt md-red" id="ddel">Remove ${what}</button>` : ""}</div></div></div>`;
      const g = (id) => document.getElementById(id), keep = () => { x.n = g("dn").value; x.ur = g("dur").value; }, again = (fn) => () => { keep(); fn(); draw(); };
      const size = () => { const v = g("dsz").value.split(/[,،]/).map((z) => z.trim()).filter(Boolean); if (v.length) x.s = Array.from(new Set(x.s.concat(v))); return v.length; };
      g("cn").onclick = () => { m.innerHTML = ""; };
      m.querySelectorAll("[data-info]").forEach((b) => (b.onclick = () => { let n = b.closest(".fl").querySelector(".inf"); if (n) n.remove(); else { n = document.createElement("div"); n.className = "inf"; n.textContent = b.dataset.info; b.closest(".lb").after(n); } }));
      m.querySelectorAll("[data-du]").forEach((b) => (b.onclick = again(() => { x.u = b.dataset.du; })));
      m.querySelectorAll("[data-dsx]").forEach((b) => (b.onclick = again(() => { x.s.splice(Number(b.dataset.dsx), 1); })));
      m.querySelectorAll("[data-dsite]").forEach((b) => (b.onclick = again(() => { x.site = !!b.dataset.dsite; })));
      if (g("duo")) g("duo").onchange = again(() => { const v = g("duo").value.trim(); if (v) x.u = v; });
      if (g("dsz")) g("dsz").onkeydown = (e) => { if (e.key !== "Enter") return; e.preventDefault(); e.stopPropagation(); keep(); if (size()) { draw(); g("dsz").focus(); } };
      if (g("dven")) g("dven").onclick = () => { m.innerHTML = ""; S.stoTab = "vendors"; S.mdf = ""; RB.render(); };
      g("dpic").onclick = () => {
        const f = document.createElement("input"); f.type = "file"; f.accept = "image/*";
        f.onchange = async () => {
          if (!f.files[0]) return;
          try {
            const j = await RB.shrink(f.files[0], 480), id = "c_" + RB.id();
            if (!RB.DEMO) await RB.tref().collection("storePics").doc(id).set({ b: firebase.firestore.Blob.fromBase64String(j) });
            pics[id] = "data:image/jpeg;base64," + j; keep(); x.pic = id; draw();
          } catch (e) { g("derr").textContent = "Couldn't save the picture: " + (e.message || e); }
        };
        f.click();
      };
      g("dsave").onclick = () => {
        keep(); x.n = x.n.trim().replace(/\s+/g, " "); x.ur = x.ur.trim(); if (g("dsz")) size(); if (g("duo") && g("duo").value.trim()) x.u = g("duo").value.trim();
        if (!x.n) { g("derr").textContent = "A name is needed."; return g("dn").focus(); }
        const c = copy(), r = old ? find(c, at) : null, list = old ? r.list : up === "" ? c.depts : what === "section" ? find(c, up).x.secs : find(c, up).x.items;
        if (old && (!r.x || r.x.id !== x.id)) { m.innerHTML = ""; RB.render(); return RB.toast("The list changed meanwhile. Open it again."); }
        if (what === "section" && c.depts.some((d) => d.secs.some((s) => s.id !== x.id && s.n.toLowerCase() === x.n.toLowerCase()))) { g("derr").textContent = "There is already a section with this name."; return; }
        if (old) list[r.i] = x; else list.push(x);
        // Vendors are linked to a section by its name.
        if (old && what === "section" && old.n !== x.n) D.vendors.filter((v) => (v.sells || []).includes(old.n)).forEach((v) => RB.Store.put("vendors", v.id, { sells: v.sells.map((z) => (z === old.n ? x.n : z)) }, true, true));
        if (!old && what === "department") S.stoDept = x.id; if (!old && what === "section") S.stoSec = x.id;
        m.innerHTML = ""; save(c, what + " " + x.n + (old ? " changed" : " added")); RB.render();
      };
      if (g("ddel")) g("ddel").onclick = () => RB.confirm(`Remove the ${what} “${esc(old.n)}”${what === "item" ? "" : " and everything in it"}? It goes from the phones too.`, "Remove", () => {
        const c = copy(), r = find(c, at); if (!r.x || r.x.id !== old.id) return;
        r.list.splice(r.i, 1); save(c, what + " " + old.n + " removed");
      }, true);
    };
    draw(); if (fresh) document.getElementById("dn").focus();
  }

  // ------------------------------------------------------------------ buttons
  function location(i) {
    const old = i === null ? "" : now().houses[i], note = old ? '<button type="button" class="link md-red" id="locdel">Remove this location</button>' : "";
    RB.form(old ? "Edit location" : "Add location", [{ k: "n", label: "NAME", value: old, ph: "e.g. 19A" }], "Save", async (v) => {
      const n = v.n.trim().replace(/\s+/g, " ").slice(0, 40), m = copy(); if (!n) return "Type a name.";
      if (m.houses.some((h) => h !== old && h.toLowerCase() === n.toLowerCase())) return n + " is already in the list.";
      m.houses = m.houses.filter((h) => h !== old).concat([n]).sort(cmp);
      if (old && old !== n) D.contractors.filter((c) => (c.locs || []).includes(old)).forEach((c) => RB.Store.put("contractors", c.id, { locs: c.locs.map((z) => (z === old ? n : z)) }, true, true));
      save(m, old ? "location " + old + " renamed to " + n : "location " + n + " added");
    }, note);
    const del = document.getElementById("locdel");
    if (del) del.onclick = () => RB.confirm(`Remove ${esc(old)} from the list? Demands already sent keep it.`, "Remove", () => {
      const m = copy(); m.houses = m.houses.filter((h) => h !== old);
      D.contractors.filter((c) => (c.locs || []).includes(old)).forEach((c) => RB.Store.put("contractors", c.id, { locs: c.locs.filter((z) => z !== old) }, true, true));
      save(m, "location " + old + " removed");
    }, true);
  }
  function vendor(v) {
    const secs = now().depts.flatMap((d) => d.secs.map((s) => s.n));
    RB.form(v ? "Edit vendor" : "Add vendor", [{ k: "n", label: "NAME", value: v ? v.n : "" }, { k: "wa", label: "WHATSAPP NUMBER", type: "phone", value: v ? v.wa : "" }, { k: "city", label: "WHERE IS HE?", type: "select", value: v ? v.city : "local", options: [["local", "Local"], ["other", "Other city (bilty)"]] },
      { k: "sells", label: "WHAT HE SELLS", type: "chips", options: Array.from(new Set(secs.concat((v && v.sells) || []))), value: (v && v.sells) || [] }], "Save", async (r) => {
      const n = r.n.trim().replace(/\s+/g, " "); if (!n) return "Type a name."; if (r.wa === null) return "This is not a full mobile number.";
      await RB.Store.put("vendors", v ? v.id : RB.id(), Object.assign({ n, wa: r.wa, city: r.city, sells: r.sells, isNew: false }, v ? {} : { by: RB.uidOf(), at: Date.now() }), true);
      RB.log("Vendor " + n + (v ? " changed" : " added"));
    }, v ? '<button type="button" class="link md-red" id="vendel">Remove this vendor</button>' : "");
    const del = document.getElementById("vendel");
    if (del) del.onclick = () => RB.confirm(`Remove ${esc(v.n)}? Old demands keep the name.`, "Remove", async () => { await RB.Store.del("vendors", v.id); RB.log("Vendor " + v.n + " removed"); }, true);
  }
  function saveFlow(x, note) { const f = Object.assign({}, flow(), x); D.storeFlow = f; RB.Store.saveConfig("storeFlow", f); RB.log("Material steps: " + note); RB.stSaved(); }

  RB.storeBind = (root) => {
    const all = (q, fn) => root.querySelectorAll(q).forEach(fn), one = (q) => root.querySelector(q);
    if (!now()) return;
    all("[data-stotab]", (b) => (b.onclick = () => { S.stoTab = b.dataset.stotab; S.mdf = ""; RB.render(); }));
    RB.matFindBind(root);
    all("[data-stodept]", (b) => (b.onclick = () => { S.stoDept = b.dataset.stodept; S.stoSec = ""; RB.render(); }));
    all("[data-stosec]", (b) => (b.onclick = () => { S.stoSec = b.dataset.stosec; RB.render(); }));
    all("[data-stonew]", (b) => (b.onclick = () => drawer(b.dataset.stonew, true)));
    all("[data-stoedit]", (b) => (b.onclick = () => drawer(b.dataset.stoedit)));
    all("[data-stoitem]", (b) => (b.onclick = () => drawer(b.dataset.stoitem)));
    if (one("#locadd")) one("#locadd").onclick = () => location(null);
    all("[data-locedit]", (b) => (b.onclick = () => location(Number(b.dataset.locedit))));
    const ven = (id) => D.vendors.find((v) => v.id === id);
    if (one("#venadd")) one("#venadd").onclick = () => vendor(null);
    all("[data-venedit]", (b) => (b.onclick = () => vendor(ven(b.dataset.venedit))));
    all("[data-venok]", (b) => (b.onclick = async () => { const v = ven(b.dataset.venok); await RB.Store.put("vendors", v.id, { isNew: false }, true); RB.log("Vendor " + v.n + " checked"); RB.render(); }));
    if (one("#conadd")) RB.contractorsBind(root);
    all("[data-flwho]", (e) => (e.onchange = () => {
      const k = e.dataset.flwho, v = e.value, name = STEPS.find((s) => s[0] === k)[1], put = (w, t) => { saveFlow({ who: Object.assign({}, flow().who || {}, { [k]: w }) }, name + " goes to " + t); RB.render(); };
      put(v[0] === "u" ? [v.slice(2)] : v.slice(2), v[0] === "u" ? (RB.member(v.slice(2)) || {}).name : v.slice(2));
    }));
    if (one("[data-flbuy]")) one("[data-flbuy]").onclick = () => RB.form("Who can buy?", [{ k: "u", label: "PEOPLE", type: "chips", options: staff().map((m) => m.name), value: buyers().map((m) => m.name), hint: "Tick one or more. When the store manager taps “To purchaser”, he sees only these people and picks one." }], "Save", async (r) => {
      const l = staff().filter((m) => r.u.includes(m.name)).map((m) => m.uid); if (!l.length) return "Tick at least one person.";
      saveFlow({ who: Object.assign({}, flow().who || {}, { buy: l }) }, "Buy goes to " + r.u.join(", ")); RB.render();
    });
    all("[data-fltime]", (e) => (e.onchange = () => { const k = e.dataset.fltime; saveFlow({ time: Object.assign({}, flow().time || {}, { [k]: e.value }) }, STEPS.find((s) => s[0] === k)[1] + " time " + e.selectedOptions[0].textContent); }));
    all("[data-flsw]", (b) => (b.onclick = () => { const v = !b.classList.contains("on"); b.classList.toggle("on", v); b.setAttribute("aria-checked", v); saveFlow({ [b.dataset.flsw]: v }, b.getAttribute("aria-label") + (v ? " on" : " off")); }));
    if (one("#flwa")) one("#flwa").onchange = (e) => saveFlow({ waText: e.target.value.trim() }, "extra line on the WhatsApp order");
  };
})();
