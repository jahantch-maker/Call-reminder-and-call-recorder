/* Settings › Rules (27 Nov, R1-R3): every rule of the app and the portal in simple English, with an example, grouped
 * under headings, with a search bar. Read only. Who sees it: owners, and people with Access › "See Rules".
 * EVERY build updates this list when a rule is added, changed or removed (the "v" says in which version). */
(function () {
  "use strict";
  const RB = window.RB, esc = RB.esc;
  // [heading, [[rule, what it does, example, version changed]]]
  RB.RULES = [
    ["Duty hours and quiet time", [
      ["Duty hours", "Each person's duty hours come from their timetable (Team › Timetables). No timetable = 11 AM to 9 PM. The weekly off day and Settings › Holidays have no duty hours.", "Timetable 10 AM to 7 PM, Friday off: Friday has no duty hours at all.", "0.61.0"],
      ["Notification window", "Automatic team notifications, reminders and texts to staff only come from 30 minutes before duty starts until 1 hour after it ends.", "Duty 11 AM to 9 PM: automatic ones come 10:30 AM to 10 PM.", "0.61.0"],
      ["Night bundle", "Automatic notifications outside the window wait. When the window opens they come as ONE notification: “8 updates while you were off”.", "Three “Done, check it” at 11 PM arrive at 10:30 AM as “3 updates while you were off”.", "0.61.0"],
      ["Text info waits too", "For team members, info about texts (sent, failed, to review, a reply, daily list sent) outside the window also waits for the bundle.", "“Sent to Ali ✓” at 11:40 PM comes in the morning bundle.", "0.61.1"],
      ["Night Timeline messages", "Outside the window, Timeline messages still show, but silently. An @mention of you still rings.", "At midnight “@Ali please check” rings on Ali's phone; a plain message is silent.", "0.61.0"],
      ["Set times always ring", "Anything with a set time (call-back reminder, My task, follow-up, plot step due) always comes at its time, day or night.", "A call-back set for 11:30 PM rings at 11:30 PM.", "0.61.0"],
      ["Quiet hours switch", "Phone Settings › Notifications › Quiet hours. On (default): automatic notifications keep to the window above. Off: they come at any time, also at night, on the off day and on holidays. The office can lock it on (Settings › Phone app settings › Notifications); then the row is grey with 🔒 on the phone. The owner can always change it, unless “Lock my phone like the team” is on.", "Testing on Friday (your off day): turn Quiet hours off and every notification comes at once.", "0.62.0"],
      ["Working time counts", "Every “after N hours” rule counts only working hours: nights, the off day and holidays don't count.", "Task given 8 PM, rule “after 2 h”, duty ends 9 PM, starts 11 AM: it fires at 12 noon next day.", "0.61.0"],
    ]],
    ["Tasks you give", [
      ["Who you can give tasks to", "Settings › Team rules and access › Team and tasks › Giving tasks. “Give tasks down his branch” = everyone below him in the chart. “Give tasks sideways” = colleagues with the same head. “Give tasks to everyone” (off by default) = every seat, owners too; while it is on, the other two show on and greyed, and turning it off brings back what they were. Owners can always give tasks to everyone. The phone's Team list follows this, also offline.", "Customer Service Officer with “everyone” on: his Team list shows the owner too.", "0.65.2"],
      ["No deadline picked", "If the person hasn't picked a deadline after the set working hours (Access › Date rules, default 4 h), the giver gets a reminder.", "Task given 10 AM, no deadline by 2 PM: “Pick your deadline” reminder.", "0.55"],
      ["Not seen · SMS", "If the task isn't opened after the set working hours (default 2 h), the giver's phone sends one SMS; a second one at the start of the next working day; then the giver is told to call.", "Not opened by 1 PM: SMS “New task from Ali…”.", "0.42"],
      ["Deadline locked", "On (default): once the person sets a deadline, they can only press 📅 Extend deadline and wait for approval.", "Deadline Friday 5 PM: to move it, they ask; the giver approves or keeps it.", "0.55"],
      ["Extend without asking", "How many times the person may move their own deadline without asking (default Never).", "Set to 1×: the first move goes through, the second one asks.", "0.55"],
      ["Not done yet", "↩ Not done yet sends the task back with a reason; their own reminder is cleared so they set it again.", "“Photo missing”: the task comes back to them with that reason.", ""],
      ["Undo after Done", "Done, Received ✓ and Reopen reach the other phone only after the 5-second Undo bar closes. Undo inside those 5 seconds changes nothing for the other person. If the app is closed or offline, it goes on the next sync.", "Basharat ticks Done, then Undo: the giver never sees “Done, check it”.", "0.65.0"],
      ["Reopen after Done", "The person who got the task can ↩ Reopen it after Done: it opens again for both, the giver's “Done, check it” goes, and the Timeline says “↩ Reopened by <name>”. Once the giver taps Received ✓, Reopen is not offered.", "Husnain ticks Done by mistake, then Reopen: the task is open again on both phones.", "0.65.0"],
      ["Edit a task you gave", "Only the giver edits a given task; the person who got it has no Edit or Delete. New wording goes everywhere (both phones, the website, notifications, search; the old wording no longer matches), with a Timeline line “✎ Task changed: old → new”.", "“Buy 10 bags” → “Buy 12 bags”: Basharat's phone shows 12 bags.", "0.65.0"],
      ["Edit › person", "Open task: another team member = the task moves to them. Someone outside the team = the team member's task is cancelled and leaves their phone (not counted in Team Performance), your follow-up goes on with the outside person and keeps the Timeline (“➜ Now with Riaz (outside the team)”). On a “Done, check it” task the person is locked: use ➜ Next part.", "Edit picks vendor Riaz: Husnain's task is cancelled.", "0.65.0"],
    ]],
    ["Urgent task with no deadline", [
      ["First reminder", "An urgent task with no deadline reminds the person after the set working hours (Access › Date rules, default 2 h).", "Given 11 AM, default: reminder at 1 PM.", "0.61.0"],
      ["Repeats", "It repeats with the same gap, the set number of times (default 3), and stops as soon as a deadline is set.", "Reminders at 1 PM, 3 PM and 5 PM, then no more.", "0.61.0"],
      ["Giver is told", "Each time, the giver gets “🔴 Name hasn't set a date” (inside duty hours only). Several at once come as one notification.", "Two urgent tasks waiting: “🔴 2 urgent tasks still have no date”.", "0.61.0"],
      ["How it shows", "The person's style is set on the website: Full screen (ringing popup), Normal (notification) or Off.", "Full screen: the phone rings like a call-back reminder.", "0.61.0"],
      ["Backup SMS", "Only if the task never reached the person's phone, the giver's phone sends one SMS (from the giver's SIM).", "Their phone is off all day: one SMS goes so they know.", "0.61.0"],
    ]],
    ["Timeline buttons", [
      ["⚠ Stuck pauses the task", "Stuck needs a reason (typed or voice). The task's deadline and late time pause until the giver answers. The pause shows as “⏸ Paused 2h 10m”.", "Stuck at 2 PM, giver answers 4:10 PM: deadline moves 2 h 10 m later.", "0.61.0"],
      ["Stuck count", "Team Performance shows how many times each person pressed Stuck. The score doesn't change.", "“⚠ Stuck 3× · paused 5h”.", "0.61.0"],
      ["Ask removed", "The ❓ Ask button is gone: a normal message (or @someone) does the same. Old Ask messages show as normal messages.", "", "0.61.0"],
      ["📅 Extend deadline", "Asks the giver for a new deadline with a reason; the giver approves or keeps the old one.", "", "0.55"],
    ]],
    ["Timeline attachments", [
      ["📎 Attach", "The 📎 in a Timeline has Camera, Gallery, Files (on the phone) and From WhatsApp. Photos are always made small (about 150 KB). Voice notes, documents and videos can be up to 15 MB.", "A 20 MB video: “Too big, share a smaller file”.", "0.62.0"],
      ["From WhatsApp", "Tap From WhatsApp in the task, then in WhatsApp hold the photo, voice note or file › Share › RB360. It lands in the same task, marked “↪ from WhatsApp”. Sharing to RB360 from any other app asks which open task it is for.", "A plot owner sends his CNIC photo on WhatsApp: share it to RB360 and it goes into his plot step.", "0.62.0"],
      ["No internet", "Attaching works with no internet. The file shows 🕓 and goes up by itself when data is on.", "", "0.62.0"],
      ["Opening files", "Tap a document to open it, a video to play it, a voice note's ▶ to play it. The website shows them in the task's Timeline too.", "", "0.62.0"],
      ["Kept 90 days", "Like photos and voice notes, attached files are removed 90 days after the task closes. The message text stays.", "", "0.62.0"],
    ]],
    ["Plot files", [
      ["Waiting for plot owner: reason", "Pressing Waiting for plot owner opens a window. A reason is needed (type it or use 🎤). You can also pick the day he said he will come, and a time if he gave one. It shows on the step, the Timeline and the website.", "“Out of city · comes Thu 3 Dec”.", "0.62.0"],
      ["Come-day reminder", "Day only: a reminder at the start of your duty that day. Day and time: a reminder exactly at that time. It works with no internet. Until that day the daily “still waiting” reminder stops. If the day passes and you haven't pressed Plot owner came, the daily reminder starts again the next working day.", "He says he will come Thursday: reminder Thursday at the start of your duty, “⏳ Plot 214 · Ali Raza said he would come today”.", "0.62.0"],
      ["Waiting for plot owner: how the time pause works", "When you press Waiting for plot owner, the task's clock stops. When you press Plot owner came, the clock starts again, and the due time moves later by exactly the duty hours you waited. Nights, your weekly off day and holidays are not counted.", "A step gets 2 working days. Duty is 9 AM to 6 PM, Friday off. The task comes Monday 10 AM, so it is due Wednesday 10 AM.\n• You press Waiting on Monday 3 PM. The plot owner comes Tuesday 11 AM. You waited 3 duty hours on Monday (3 to 6 PM) and 2 on Tuesday (9 to 11 AM) = 5 hours. New due time: Wednesday 3 PM.\n• You press Waiting on Monday 11 AM. He comes the same day at 5 PM = 6 hours. New due time: Wednesday 4 PM.\n• You press Waiting on Thursday 4 PM. He comes Saturday 10 AM. Thursday 2 hours + Friday 0 (off day) + Saturday 1 hour = 3 hours. The due time moves 3 duty hours later.", "0.62.0"],
      ["List of waits", "Each step keeps every wait (from, to, duty hours, reason, the day he said). Plot files shows “⏸ 2 waits · 7h paused” on the step; open the step to see each wait. Team Performance › Person shows “⏸ Plot owner waits 4× · paused 12h”. The score doesn't change.", "", "0.62.0"],
      ["Photo needed lines", "Checklist lines marked “Photo needed” in the SOP sheet show 📷. They can't be ticked until at least one photo is added (Camera or Gallery, then the photo editor). Several photos can be added. A small × on a photo removes it (only the person who added it, and only until Done). Removing the last photo unticks the line. The photos also go on the Timeline and show on the website.", "“RB contractor built 4 corner pillars”: add 3 photos of the pillars, then tick the line.", "0.62.0"],
    ]],
    ["Reminders set by the office", [
      ["Dossier reminder", "Up to 2 per person, each “duty end minus or plus N minutes” (default 1 hour before and at duty end). Full-screen popup with the unticked tasks, Open dossier and Skip. Only when something due is unticked.", "Duty ends 9 PM: popups at 8 PM and 9 PM if a task is unticked.", "0.61.0"],
      ["Dossier Skip", "Each Skip is quietly noted and shown in that person's Team Performance. Score not changed.", "“📋 Dossier reminder skipped 2× this week”.", "0.61.0"],
      ["Review reminder", "Up to 2 per person the same way (default 8 h and 3 h before duty end). Only when something is waiting. Snooze and Skip.", "Duty ends 9 PM: 1 PM and 6 PM.", "0.61.0"],
      ["Never on off days", "Office reminders never come on the weekly off day or a holiday.", "Friday off: no dossier or review popup on Friday.", "0.61.0"],
      ["Works offline", "The phone keeps the last settings from the website and sets its own alarms, so reminders work with no internet, after a restart and in battery saver.", "Mobile data off all day: the 8 PM popup still comes.", "0.61.0"],
    ]],
    ["Full-screen popups", [
      ["🔇 Silence", "Every full-screen popup has a yellow Silence button at the bottom. It stops the sound and vibration; the popup stays.", "", "0.61.0"],
      ["Side buttons", "Volume up/down or the power button stop the sound and vibration at once; the popup stays on screen.", "", "0.61.0"],
      ["Plot step due", "A plot file step rings full screen at its due time (office can set Normal or Off), with a heads-up before (default 1 hour; it can be Full screen too). When the step is first given, it also rings full screen (its own row: New plot step; it waits for the notification window unless Quiet hours is off).", "Step given 11 AM, due 8 PM: ringing popup at 11 AM, heads-up at 7 PM, ringing popup at 8 PM.", "0.62.2"],
      ["New plot step popup", "A newly given plot file step has its own popup look: NEW PLOT FILE TASK, then the plot number, plot owner, stage and step, the step name in big text, the deadline in yellow, and who sent it with their role. Steps that reach a person at the same time come in ONE popup that rings once, one row per step with its deadline; Open in app then goes to My tasks. All other full-screen popups keep their old look.", "Step 1.1 done gives Umair's file 3 steps for you: one popup “3 NEW PLOT FILE TASKS” lists all 3.", "0.62.3"],
      ["Call-back reminder set by the office", "Settings › 📱 Phone app settings › Reminder style: Reminder style, full-screen seconds and whether the popup sound repeats start as 🔒 Locked, so the office sets them for each person. Each person can still pick his own popup and notification ringtone unless the office locks those too.", "Office sets Banner only for Ali: his call-back reminders come as notifications and he can't switch them to full screen.", "0.63.0"],
      ["Popup ringing time", "Every full-screen popup rings (and vibrates) for at most 1 minute if nobody reacts; the popup itself stays on screen. Phone Settings › Reminder style › Popup ringtone: “Repeat until I react” rings up to that minute, “Play once” plays the sound one time and vibrates 3 times. Default popup tone for everyone: RB Soft Chime (RB's own tone; set on every phone once with 0.62.4, each person can pick another after).", "Nobody taps the popup: it goes quiet after 1 minute and waits on screen.", "0.62.4"],
      ["Popup on a locked phone", "A full-screen popup opens over everything when the phone allows “Display over other apps”. Without it, it still opens on the lock screen or a dark screen through Android's full-screen notification (Android 14+: “Full-screen notifications” must be allowed); while the phone is in use it shows as a banner.", "", "0.62.2"],
      ["Notification styles", "The office sets each kind of team notification per person: Full screen, Normal or Off. Read only on the phone.", "", "0.61.0"],
    ]],
    ["After-call popup", [
      ["Only in duty hours", "On by default: outside the notification window calls don't show the popup, unless the number has an open task with you. The office can lock this switch.", "A family call at 11 PM: no popup.", "0.61.0"],
      ["Close by itself", "Off by default. When on (5 to 60 s, 15 s when turned on), a live countdown closes it like Skip. Any touch keeps it open.", "15 s: “⏱ Closes in 12s · touch to keep it open”.", "0.61.0"],
      ["Hold to call", "Off by default. When on, “Call again” calls only after holding it 1 or 2 seconds. A quick tap shows a hint.", "", "0.61.0"],
      ["Per SIM", "A SIM can be switched off; its calls stay quiet unless the number has an open task.", "", "0.44"],
    ]],
    ["Texts and WhatsApp lists", [
      ["Text messages switch", "Off (Access › Calls and texts): every SMS part disappears from the phone, including home lists, widgets, the calendar, reviews and the morning summary. Scheduled texts pause and nothing is deleted; they come back when it is on. Team SMS are not affected.", "Switched off: texts vanish from Home, the widget and the calendar. Switched on again: they all come back.", "0.61.1"],
      ["Task list message", "Lists go in groups: 🔴 Late, ⏳ No time yet, 📅 Today, 🗓 Later, numbered, with a blank line after each task. WhatsApp shows the headings in bold.", "*Ali, your open tasks (27 Nov)* … 1. Send the map / Due 25 Nov, 5:00 pm · T-12", "0.61.0"],
      ["Send which tasks?", "Before sending, you tick the groups. Late, No time yet and Today are ticked; Later isn't. The daily list sends the first three.", "", "0.61.0"],
      ["Pending list from the website", "Team Performance › Person › Send pending list on WhatsApp: all open tasks from everyone (not dossier); “Last sent” shows who sent it last.", "", "0.61.0"],
    ]],
    ["Phone and backup", [
      ["Cloud backup", "Each phone backs up every night (7 nights kept). Normally only while charging; if 2 days pass without one, it uploads anyway.", "", "0.61.0"],
      ["Last seen", "Team › People shows when each person last used the phone app: green “● Active now” if it was open in the last 15 minutes, otherwise “Last seen” with the time. The phone sends it when the app opens and every 10 minutes while it stays open. “Not opened yet” = this phone never sent it.", "Ali's phone last sent it at 3:40 PM: until 3:55 PM he shows Active now, then “Last seen today 3:40 PM”. A day before: “Last seen 26 Nov, 3:40 PM”. Click “Last seen” at the top of the list to sort: first click puts the people who haven't opened the app for longest at the top.", ""],
      ["Last backup", "Team › People shows each phone's last backup; red after 2 nights.", "", "0.61.0"],
      ["Web settings received", "Every time the website changes someone's settings it notes the time, and their phone writes back which change it has. Team › People › Phone health shows “✓ Web settings: up to date”, or in red “✗ Web settings: old” with the red dot next to the name. Phones older than 0.62 show nothing new.", "You change Ali's date rules at 5:09 PM while his phone is off: it shows “old” until he opens the app with internet on.", "0.62.0"],
      ["Settings search", "Phone Settings has a search bar at the top. Type a word and tap the page it is on.", "Type “quiet” → Notifications. Type “theme” → Appearance.", "0.62.0"],
      ["Voice typing", "The 🎤 in message and note boxes is on for everyone (existing phones were switched on once; anyone can turn it off in Settings › Voice typing). Languages: Urdu (default) and English.", "", "0.62.0"],
      ["Phone health", "Each phone reports its version and permissions when online. People with “See phone health” see a card and a red dot when something is off.", "", "0.61.0"],
      ["Sign-in screen", "New installs start with Sign in with Google or Use without an account (guest, no team parts). After a phone joins the team, Guest never comes back.", "", "0.61.0"],
      ["Look", "New installs start in Light with Small text; existing phones were switched once. Anyone can change it in Settings › Appearance.", "", "0.61.0"],
      ["Google Calendar", "On by default. Shows only the calendars of the Gmail signed in to RB360 (main one on, others off). Holidays and birthdays are hidden.", "", "0.61.0"],
    ]],
    ["Phone settings from the website", [
      ["Same as the phone", "Settings › 📱 Phone app settings lists every phone Settings page with the same names, order and icons as the phone. Pick a page in the second menu.", "Phone Settings › Calls & texts › WhatsApp = website Phone app settings › WhatsApp.", "0.63.0"],
      ["🔒 Locked or 📱 His choice", "Every row has a tag. 🔒 Locked: you set the value on the website and his phone takes it; on the phone the row is grey with 🔒 after its name and can't be changed; tapping it shows “🔒 Set by Jahanzaib on the website” (the owner's first name). Changed in 0.63.2. 📱 His choice: the row is grey (“He sets this on his phone”) and the website doesn't show or change his value. Click the tag to switch.", "Lock Morning summary › Time at 8:00 AM for Sales: every Sales phone gets its summary at 8 AM.", "0.63.0"],
      ["Which rows start locked", "Rows the office already set before (Task rules, Reminder style, full-screen seconds, repeat, Review and Dossier reminders) start as 🔒 Locked. Every other row starts as 📱 His choice, so nothing changes on phones until you lock it.", "", "0.63.0"],
      ["Designation then person", "Locks and values are set per designation; a person's own change wins and shows “✎ changed”. “Copy all…” and “Copy this section to…” copy the locks too.", "", "0.63.0"],
      ["Phone only", "Rows marked “Phone only” (like backup or setup steps) can only be done on the phone itself.", "", "0.63.0"],
      ["Works offline", "A locked value is saved on the phone the next time it is online, then keeps working with no internet, after a restart and in battery saver.", "", "0.63.0"],
      ["Lock my phone like the team", "Owner only, on top of the Phone app settings menu (changed in 0.63.1). On: the owner's own phone follows the Locked rows like a team member's, so he can test them. Off (default): his phone keeps its own settings. Only the owner sees this switch.", "Turn it on, lock Theme = Dark for yourself, and your phone turns dark.", "0.63.0"],
    ]],
    ["Meetings", [
      ["Six steps", "A meeting runs in 6 steps: Attendance · Last tasks · Team Performance · Today's points · Read-back · Minutes and close. Settings › Meetings sets the order, the minutes and which steps are on; Minutes and close is always on and last.", "Daily default: 1 + 2 + 3 + 1 + 2 = 9 min (Team Performance off).", "0.64.0"],
      ["Full screen", "A running meeting fills the page; only the main left menu stays, with a green dot on Meetings. On other pages a bar says “Meeting running · back to the meeting”.", "", "0.64.0"],
      ["One bottom bar", "+ Task, + Note and + Point are only in the bottom bar of a running meeting (and + Task in a meeting still open for changes). “Today: 2 tasks · 1 note · 1 point ▾” opens everything recorded so far.", "No + Task on Meeting tasks or inside Team Performance.", "0.64.0"],
      ["Task, not action", "What a person must do after a meeting is a Task: it goes to their phone with the 🤝 Meeting label. A decision with no task is written as a note.", "“Office starts at 9:30 AM from 1 Dec” = note.", "0.64.0"],
      ["Meeting days and time", "Settings › Meetings: the daily meeting has a time and its days (default Sat–Thu, 11 AM); the weekly meeting has a day and a time (default Saturday, 11 AM). Holidays are skipped.", "Daily 10:30 AM, Sat–Thu.", "0.65.0"],
      ["Who joins", "Settings › Meetings: tick the people of the daily and of the weekly meeting. Attendance and the + Task person list show only them (+ Task has “Show everyone” for the rest). While nobody is ticked, the whole team shows.", "Weekly meeting: managers only.", "0.65.0"],
      ["Team Performance step people", "Settings switch “Team Performance step shows only this meeting's people” (one switch for daily and weekly, starts ON). The Team Performance section outside meetings always shows everyone.", "", "0.65.0"],
      ["+ Task date and time", "What → Who → Date → Time. The calendar greys that person's off days and holidays; they can't be picked. Time is a list of that person's duty hours in 30-minute steps (today hides passed times). Nothing is filled in by itself; Give task waits for a time. Changing the person clears a date that is the new person's off day. No timetable = 11 AM–9 PM, Friday off. ✎ Fix uses the same picker.", "Bilal (Friday off): Fri 4 Dec is grey.", "0.65.0"],
      ["Tmrw · Thu · Next meeting", "Tmrw and Thu pick the date, then the time list opens. Next meeting gives the date and the meeting's start time itself: in a daily meeting the next daily meeting, in a weekly meeting the next weekly one, holidays skipped. A shortcut on that person's off day or a holiday is grey.", "Daily meeting Sat 10:30 AM → Next meeting = Sun, 10:30 AM.", "0.65.0"],
      ["Attendance", "Step 1: Present or Not here yet (one tap). At Minutes and close each Not here yet must be set to Came late, Leave or Absent before the meeting can close.", "Bilal walks in at 10:20: at the end tap Came late.", "0.64.0"],
      ["Last tasks", "The last closed meeting's tasks (late first), then older meeting tasks still open with the meeting they came from.", "“📅 Sun 22 Nov · Weekly meeting”.", "0.64.0"],
      ["Team Performance in the meeting", "Step 3 is the Team Performance page itself (Overview · Person · Late reasons), live, with the same numbers. Clicks stay in the meeting.", "", "0.64.0"],
      ["Points", "A point is something to discuss: noted on the phone (Settings › New point for next meeting), raised with + Point, or left from the last meeting. Each has Make task · Add to notes · Next meeting. Points nobody handled move to the next meeting by themselves; “Moved 2×” shows when one moved twice or more.", "Faisal notes “Site 4 needs a second water tank” at 4 PM: it shows in the next meeting with his name.", "0.64.0"],
      ["Read-back", "Each task is read aloud and tapped Agreed. ✎ fixes a wrong person or date. Next asks first if some are not agreed.", "“2 tasks not agreed yet. Go on anyway?”", "0.64.0"],
      ["Open for changes", "After Close the minutes stay open for changes for the minutes set in Settings › Meetings (default 30), with a countdown and Lock now. Then they lock for good. A change after WhatsApp sharing shows “Changed after sharing · Share again”.", "Closed 10:40 with 30 min: notes can be added until 11:10.", "0.64.0"],
      ["Never closed", "A meeting whose browser was shut shows “Not closed” in Past meetings, with Continue meeting (it opens at the step it reached).", "", "0.64.0"],
      ["Meeting tasks", "Pending tasks from all meetings, grouped by meeting, late first in each, with Newest / Oldest and a person filter. Done ones are seen in Past meetings.", "", "0.64.0"],
      ["Late reasons tab", "Team Performance › Late reasons: why tasks were late in the period, red = their own reasons, grey = outside. Tap a reason to see its tasks. Seen by everyone who sees Team Performance.", "", "0.64.0"],
    ]],
    ["Phone lists", [
      ["Needs you lines", "Every Needs you line on Home opens its section with only those tasks, outlined for a moment, with a chip like “📅 Need your deadline · 5 ✕”. The list is live: a task leaves when it no longer fits (deadline set) and a new one joins. When the last one goes: “✓ All done” for 2 seconds, then the normal view. Leaving the tab clears it; a Timeline opened and closed keeps it.", "“5 tasks need your deadline” → My tasks with those 5.", "0.65.0"],
      ["Swipe lists", "My tasks: swipe left or right to change the list (All → Plot files → Assigned to me → …). Follow-ups: a name row under Open | Done (All, then the people with follow-ups in that tab, most first, ties A–Z, “No person” last); swipe moves along it. The page slides with your finger anywhere on the screen, and the line under the tab slides along; a tap on a tab slides there too. Both rows have the same height, badges and gaps. Leaving the tab and coming back lands on All.", "Swipe left on All in Follow-ups: the next person's follow-ups slide in from the right.", "0.65.1"],
      ["Contacts button", "Contacts opens the phone's own Contacts app straight away. If it can't, the usual Android choice shows.", "", "0.65.0"],
      ["Cards", "An opened card shows no name · number line (the chip has the name) and the list only when it is a real list; “No list” is never shown.", "", "0.65.0"],
    ]],
    ["Access", [
      ["Pick a person or designation", "One picker with the person's photo (or the designation's colour) inside it; the name shows only once. ‹ and › beside it go to the previous and next one in the list.", "On Theme, press › to check the next person without opening the list.", "0.63.1"],
      ["Late reasons vs Not done reasons", "Both live in Phone app settings › Task rules, each with an ⓘ. Late reasons: picked by the person doing a task when he moves a deadline, asks for more time or finishes late; one list for the whole office (🏢 Whole office, edited in the card below); they feed Team Performance › Late reasons, and Outside ones don't count in the score. Not done reasons: picked by the giver when he sends a task back with ↩ Not done yet; can be 🔒 Locked or 📱 His choice per designation or person.", "“Material late” = late reason. “Photo missing” = not done reason.", "0.63.1"],
      ["Two plot file switches", "Permissions › In the portal › “Plot files page on the website” decides if he can open the Plot files page here. Phone app settings › New plot file › “New plot file button on his phone” decides if his phone can open a new file. They are separate.", "Front Desk: phone button On, website page Off.", "0.63.1"],
      ["Designation then person", "Each designation has defaults; a person's own changes win (“✎ changed”, tap it to go back to default).", "", ""],
      ["Copy to", "“Copy all…” copies every section; each section's “Copy this section to…” copies only that section. Works for designations and people.", "", "0.61.0"],
      ["Owners", "The app owner can do everything; call recording still needs them to turn it on in their phone.", "", ""],
      ["One section at a time", "Settings (owners only) starts with “Phone and access”: 📱 Phone app settings (every phone Settings page) and 🔐 Permissions (Team and tasks, In the portal). A second menu beside the page lists the pages. Each phone page says where it sits on the phone (“📱 On the phone: Settings › …”). Only rows that differ from the designation show “✎ changed”.", "Open Permissions › In the portal to set which website pages he can open.", "0.63.0"],
      ["Settings layout", "Every Settings page uses the free space: whole cards in two columns on a laptop (one column on a narrow window or a phone), one short row height everywhere, and an ⓘ right after each setting's name with its full explanation. Office lists used on phones (Holidays) say “📱 Used on phones: …” under their name.", "Settings › Notifications: Quiet hours and Plot files in the left column, Team tasks and Dossier in the right.", ""],
    ]],
    ["Website settings", [
      ["Left menus", "Settings and Documents pick their pages from a left menu on a white card. Settings › Phone app settings and Permissions have a second menu right beside it; the page sits in the middle of the space left over. Each section remembers the page you last opened.", "Open Documents › SOPs, go to Team, come back: Documents opens on SOPs again.", "0.63.1"],
      ["Rows look", "Rows in lists and tables are light blue strips with a dark blue line on the left, the selected or hovered one darker, so they never blend into the white card.", "Plot files, Documents, Reading progress, Change log.", "0.63.1"],
      ["Switches and ticks save at once", "In Settings, a switch or a tick box saves the moment you click it, and “✓ Saved” shows at the bottom.", "Turning off “Needs help box” in Team Performance hides it for everyone straight away.", ""],
      ["Numbers wait for Save", "A typed number or a picked choice is not live yet: the changed row turns darker blue and a bar at the bottom shows “1 change not saved yet” with Undo and Save. Typed numbers stay even if you open another section and come back.", "Change “Red row when the score is under” from 60 to 55: nothing changes for the team until you press Save.", ""],
      ["Urdu text", "Urdu typed by the team (task titles, notes, names) shows in the Noto Nastaliq Urdu font, and its row grows a little so the tall letters are not cut.", "“سکول کے سٹور کا کام” shows in Nastaliq, the rest of the row in the normal font.", "0.64.0"],
    ]],
  ];

  const LATEST = "0.65.1";   // bump with each build: rules changed in it get the green tag
  RB.rulesHtml = () => {
    const n = RB.RULES.reduce((t, [, rs]) => t + rs.length, 0);
    // The search sits in the card's frozen top, so it stays in view while the rules scroll (Settings redesign J4).
    return `<div class="card rules st-card"><div class="subhead"><input id="rulesq" class="rulesq" placeholder="🔍 Search rules, e.g. urgent, SMS, dossier" aria-label="Search rules" style="flex:1;min-width:0;margin:0"><span class="sub" id="rulesn">${n} rules</span></div>
      ${RB.RULES.map(([h, rs]) => `<div class="rulesg"><div class="mh2 rulesh">${esc(h.toUpperCase())}</div>${rs.map((r) => { const [t, w, ex, v] = r; return `<div class="rule" data-t="${esc((h + " " + r.join(" ")).toLowerCase())}"><div class="ruleh"><b>${esc(t)}</b>${v ? `<span class="tag ${v === LATEST ? "grn" : ""}">Changed in version ${esc(v)}</span>` : ""}</div><div>${esc(w)}</div>${ex ? `<div class="rulex">Example: ${esc(ex)}</div>` : ""}</div>`; }).join("")}</div>`).join("")}
      <div class="muted" id="rulesnone" style="margin-top:12px;display:none">No rule matches.</div></div>`;
  };
  // Filters in place (no redraw), so typing never makes the page jump.
  RB.rulesBind = (root) => {
    const i = root.querySelector("#rulesq"); if (!i) return;
    i.oninput = () => {
      const q = i.value.toLowerCase().trim(); let n = 0;
      root.querySelectorAll(".rulesg").forEach((g) => { let k = 0; g.querySelectorAll(".rule").forEach((r) => { const on = !q || r.dataset.t.includes(q); r.style.display = on ? "" : "none"; k += on; }); g.style.display = k ? "" : "none"; n += k; });
      root.querySelector("#rulesn").textContent = n + (n === 1 ? " rule" : " rules");
      root.querySelector("#rulesnone").style.display = n ? "none" : "";
    };
  };
})();
