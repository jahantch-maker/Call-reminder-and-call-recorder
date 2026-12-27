package com.callbackreminder.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * What changed in each version, in plain words for the owner and the team. No personal names.
 * Every PR that bumps the version adds its own entry at the top; the What's new page shows the last three.
 */
object ChangeLog {
    data class Entry(val version: String, val date: String, val new: List<String>, val fixed: List<String>)

    const val SHOWN = 3

    val entries = listOf(
        Entry(
            "0.82.1", "27 Dec",
            new = listOf(
                "The owner can delete any material demand on the website, not only a test one",
            ),
            fixed = listOf(
                "When a demand is deleted, all its material cards leave every phone, also the ones already done",
            ),
        ),
        Entry(
            "0.82.0", "27 Dec",
            new = listOf(
                "New demand: an Urgent switch, for when work is waiting for the material. Every step of that demand shows Urgent",
                "Material steps have their own alert settings from the office: urgent and not urgent, when one arrives and at its due time",
                "The store manager can mark a demand not urgent on the Check and order card",
            ),
            fixed = listOf(
                "Material steps that are not urgent no longer open full screen the moment they arrive",
                "Timeline: ticking and unticking Order sent keeps one line, and the same action repeated right after itself shows once",
            ),
        ),
        Entry(
            "0.81.1", "27 Dec",
            new = listOf("Material: To purchaser now always shows the purchasers chosen on the website, and you tap the one who should buy"),
            fixed = listOf("Material: when no purchaser is chosen, the app says so and does not send the card"),
        ),
        Entry(
            "0.81.0", "27 Dec",
            new = listOf(
                "Material demands now go from person to person by themselves: check and order, buy, bilty, payment, goods received, verify and hand over",
                "Each step is a card with its item list to tick, WhatsApp and Call for the vendor, photos, a Waiting button and its Timeline",
                "My tasks: material steps and meeting tasks have their own tabs, Material and Meetings",
                "New demand: voice note, change or cancel an item before the store marks it, and what the store last said",
                "The store manager can order for the store itself: pick Store (refill) as the location",
                "Contractors sign in with only their WhatsApp number, once the office allows it, and see only their own demands and cards",
                "Tasks can be given to a contractor by people the office allows",
            ),
            fixed = listOf(
                "“Assigned to me” is now called “From team”",
                "Demands say Location instead of House",
            ),
        ),
        Entry(
            "0.80.2", "27 Dec",
            new = emptyList(),
            fixed = listOf(
                "Typing a phone number: the cursor stays after the last digit, so the 4th digit no longer jumps to the end",
            ),
        ),
        Entry(
            "0.80.1", "27 Dec",
            new = emptyList(),
            fixed = listOf(
                "Approving a deadline that has already passed now asks for a new deadline first",
                "A follow-up moved to a time that has already passed no longer rings at once; it waits in Overdue",
            ),
        ),
        Entry(
            "0.80.0", "27 Dec",
            new = listOf(
                "The same + button on every tab: Home, My tasks, Follow-ups, Calendar and People",
                "Tap + for My task, Follow-up task, New demand, New plot file or New point for next meeting, always in the same order",
                "New plot file and New point for next meeting moved from Settings to the + button",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.79.0", "27 Dec",
            new = listOf(
                "Store demands: tap + › New demand, pick the house, add material with pictures and sizes, and send it in one go",
                "Search or say an item, for example “25 mm elbow”, and add it straight from the list",
                "My demands shows every part you sent and the step it is on",
                "New demand shows only for people the office switches it on for",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.78.0", "26 Dec",
            new = listOf(
                "Timeline photos and voice notes download in the background as soon as a message comes, so they show at once when you open it",
                "Documents and videos on the Timeline download by themselves on Wi-Fi and then open without internet",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.77.0", "22 Dec",
            new = listOf(
                "All your tasks, settings, Timeline photos and voice notes are now kept online too, quietly in the background",
                "Sign in on a new phone and everything comes back by itself",
                "One phone at a time: signing in on a new phone signs the old one out, with nothing lost",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.76.0", "22 Dec",
            new = listOf(
                "Edit one of your follow-ups and pick a team member: Save sends it to their app as a task",
                "On a new phone the app asks to bring your tasks back from the cloud backup",
            ),
            fixed = listOf(
                "Picking a team member you can't give tasks to now says so, instead of quietly saving your own reminder",
                "Tasks you gave come back to Follow-ups on a new phone, so their Done still reaches you",
                "A new phone's backups no longer push out the old phone's last backup",
            ),
        ),
        Entry(
            "0.75.0", "16 Dec",
            new = listOf(
                "Help talks on My tasks and follow-ups show ✓ sent, ✓✓ delivered and blue ✓✓ read",
                "Tap a photo in any Timeline and swipe through all its photos",
                "The screen stays on while a voice note records",
            ),
            fixed = listOf(
                "Photos on a task passed down a chain open the right photo",
                "Long voice notes were sometimes lost with \"Too short\"",
                "A camera photo sometimes didn't attach",
                "A help ask from a helper showed with no task name",
            ),
        ),
        Entry(
            "0.74.0", "15 Dec",
            new = listOf(
                "Giving a follow-up to a team member: pick a date and it is his deadline, or leave it empty and he picks his own (no He picks / I pick switch)",
                "The Team list shows everyone in A to Z order",
            ),
            fixed = listOf(
                "Timeline message notifications come only for tasks you are part of, not ones you can only read",
            ),
        ),
        Entry(
            "0.73.0", "13 Dec",
            new = listOf(
                "My task due rings full screen like a follow-up, with Done, Snooze and Open (Settings › Notifications › My task due)",
                "Home › Needs you shows “📥 New task given to you” until you open it",
                "Your days › Today shows what you finished today; the Today ring counts only today's tasks",
                "Follow-ups shows a No date group on every list, after the dated ones",
                "“⏳ Waiting on your team” (was Team waiting on you); ✓ Noted hides an Extended card until it is extended again",
                "Monthly and every 2, 3 or 4 weeks dossier tasks on an off day or holiday move to the next working day",
                "Dossier tasks are ticked in the Today tab only",
            ),
            fixed = listOf(
                "Back from a Timeline lands on the same task, outlined for a moment",
                "Needs you and This week scroll to their tasks again",
                "Reopen on a done task you gave opens the Not done yet window",
                "Search › Recent shows each task as it is now",
                "Voice typing stops when you send, so sent words don't come back",
                "The Contacts button opens only contacts apps",
                "A quick double tap on a dossier tick no longer unticks it",
            ),
        ),
        Entry(
            "0.72.0", "11 Dec",
            new = listOf(
                "Share photos or voice notes to RB360 and start a new task or follow-up with them already attached; share more into the same task before saving",
                "Swipe the Saved and Undo bars away to the left or right",
                "Remove time also works on a follow-up for a task you gave someone (only your call-back moves to No date)",
                "When a task you passed on comes back done, it goes up only after you press Received ✓",
            ),
            fixed = listOf(
                "A task sent back with Not done yet no longer comes back as Done by itself a few minutes later",
                "Help asks (@mentions) arrive again without closing the app",
                "Searching the team list shows each person's own photo",
                "Call recording works again when the office allows it, and says so when it doesn't",
                "Home notices show their full text",
            ),
        ),
        Entry(
            "0.71.1", "10 Dec",
            new = emptyList(),
            fixed = listOf(
                "A task you passed to someone outside the team, sent back with Not done yet and “pick a new date”, now waits in No date until you set a time, instead of showing at its old time",
                "Ticking it Done in No date marks the team task done too",
            ),
        ),
        Entry(
            "0.71.0", "10 Dec",
            new = listOf(
                "Dossier: a missed weekly or monthly task stays in Today for a few extra working days with a red “1 day late” / “Last day” chip, and still rings",
                "Dossier tabs: Today in green, then All · Daily · Weekly · Monthly",
                "The reason for a dossier task not done goes to your manager, who accepts or rejects it in Home › Needs you",
                "A task done late for an outside reason waits for the giver to Accept or Reject the reason before Received",
                "One Timeline for a whole chain of passed-on tasks, with the full chain on top",
                "Phone numbers of any country: a country chip on every number box; Pakistani numbers show as 0300 1234567",
            ),
            fixed = listOf(
                "“Done, check it” comes back by itself if it went missing",
                "A task can't be passed back up its chain: use Stuck or @mention instead",
                "Notifications go away by themselves once the task no longer needs you",
                "Full-screen popups keep their buttons on screen at big display and text sizes",
            ),
        ),
        Entry(
            "0.70.0", "7 Dec",
            new = listOf(
                "Photos like WhatsApp: pick up to 10 from the Gallery at once, edit each one, ＋ adds more, a caption for each photo, and one Send ➤ sends them all",
                "Voice typing writes your words into the box while you speak, with no Google window, so nothing is lost when you tap elsewhere",
                "Plot files: a step of an old file can now come to your phone, with the papers already found ticked and lines that are not needed crossed out",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.69.0", "6 Dec",
            new = listOf(
                "Help with @ now opens the task's own Timeline: the person you ask sees the whole history, notes, photos and voice notes, and answers with text, photo or voice note",
                "The helper has ✓ Solved at the top, and the task stays in their Needs you until they press it",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.68.4", "6 Dec",
            new = listOf(
                "Follow-ups: team members come first in the name row with a green count, then everyone else",
                "Bottom bar: Projects removed; the People tab shows only when the office turns it on",
            ),
            fixed = listOf(
                "Voice note ▶ no longer spills out of its bubble or touches the text above it",
            ),
        ),
        Entry(
            "0.68.3", "6 Dec",
            new = listOf(
                "Find old recordings now looks in every Call Recorder folder in your phone's storage (also a copy in Download), and adds each recording only once",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.68.2", "6 Dec",
            new = listOf(
                "Recordings: Find old recordings adds calls recorded by an older install of the app (still in your Recordings / Call Recorder folder) to the list, with the caller from your call log",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.68.1", "6 Dec",
            new = listOf(
                "My tasks: tasks with no date now show near the top, right under Urgent and Pinned",
            ),
            fixed = listOf(
                "Home › No date: you can now mark a task Done there, like everywhere else",
                "Leaving My tasks or Follow-ups and coming back now clears every filter (☆, list, Dossier), so no task stays hidden",
            ),
        ),
        Entry(
            "0.68.0", "6 Dec",
            new = listOf(
                "Home: one swiping top card with 📢 announcements, 🏆 last week's top 3 and the notices. It turns by itself and you can swipe it with your finger",
                "📢 Announcements from the office: tap Read › to see all of it and zoom the photo. Urdu shows in Nastaliq",
                "🏆 Top performers: last week's top 3 with their photo and medal, for the whole week",
                "Follow-up tasks given to many people on the website make your follow-ups on your phone, one per person",
                "Settings › Home top card: what the office set (which cards, their order, seconds)",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.67.3", "5 Dec",
            new = listOf(
                "Timeline: one chat look everywhere (team tasks, My tasks, follow-ups, Helping): slimmer bubbles, the time at the end of the text, a small tail on the first message",
                "Timeline: each action line starts with its time in bold, the words right after it in grey",
                "Message bar: 📷 next to the 🎙 button; inside the box only 🎤 voice typing and @",
                "Follow-ups with no date now have a Timeline link too",
                "Home › Needs you: 💬 Mentioned you, when someone @mentions you on a Timeline",
                "Hold to call: 0.5, 1 or 1.5 seconds",
                "Home: taller Needs you, Overdue and No date rows, thicker bars",
            ),
            fixed = listOf(
                "The \"Done late, why?\" window no longer comes back for a task that was opened again or deleted",
                "Voice notes kept online look the same as all other voice notes",
            ),
        ),
        Entry(
            "0.67.2", "5 Dec",
            new = listOf(),
            fixed = listOf(
                "🎤 Voice in the New follow-up window: one tap now records hands free, like in New My task",
                "While a voice note records, its bar sits where Cancel and Save are, so the window no longer grows and shrinks",
            ),
        ),
        Entry(
            "0.67.1", "5 Dec",
            new = listOf(
                "Tasks with no time are called No date everywhere: Review session, task chips, Settings, the widget and WhatsApp lists",
            ),
            fixed = listOf(
                "Tighter spacing on every screen: text takes only the room it needs, so Home, Review and lists sit closer, like the design",
                "Count pills on Home are wide again, and the Overdue and No date rows are their full height",
                "Review session cards no longer show both “No time yet” and “No time”",
            ),
        ),
        Entry(
            "0.67.0", "5 Dec",
            new = listOf(
                "A new Home: today's date, one notice at a time, a Today ring for every kind of task, the Review card and This week",
                "Review card: Needs you rows (stuck, more time, deadlines, sent back, replies, team), Overdue and No date bars, and one Start review session button",
                "Your days: Today, Tomorrow and Upcoming. Tap a day in This week to open it with its tasks highlighted",
                "Review page: All, Needs you, Overdue and No date tabs. The button reviews the tab you are on. Overdue and No date split My tasks, Follow-ups and Assigned to me",
                "Tabs now slide one page per swipe, smoothly, even on the empty space under a short list",
                "The whole 🎤 Voice chip records: tap for hands free (tap again to send) or hold to talk. The recording bar shows right above Cancel and Save",
                "Remind me before: your own chips (up to 5), changed with ✎. Times longer than the time left are hidden",
                "Long-press 📇 Contacts to choose which contacts app opens",
                "Used recently shows team members with their photo and designation",
            ),
            fixed = listOf(
                "Contacts no longer asks which app to open every time",
                "Time chips: the words always stay inside the chip, on every phone and text size. Passed recent times are hidden",
                "Less empty space at the top of the task windows",
                "Double-tapping the microphone no longer starts a recording by mistake",
            ),
        ),
        Entry(
            "0.66.0", "4 Dec",
            new = listOf(
                "New My task and New follow-up now open the same simple window, also from the after-call popup and when you edit a task",
                "Add details in one tap: write, take a photo or record a voice note",
                "Pick a person with Team, Contacts, Recent calls or Used recently; team members show their photo",
                "My task: pick How long first, then the time. Best free slots shows up to 4 times",
                "Everything you picked shows in a blue bar with a tick, and finished parts fold away",
                "⭐ Pin keeps a task on top of your list. 🔴 Urgent makes it red and puts it first, for every kind of task",
                "🔒 Private can be set when you make a My task",
                "Every follow-up now gives you a call reminder, so the switch is gone",
                "For a team member: He picks or I pick come first, with heads-ups before his deadline and his free times when your office turns them on",
                "Text messages start off for team members until the office turns them on",
            ),
            fixed = listOf(),
        ),
        Entry(
            "0.65.8", "3 Dec",
            new = listOf(
                "App updates now come at most once a day, at your first open of the day",
                "Notes, photos and voice notes on your follow-ups also show on the website for your manager",
                "Your dossier proof photos and voice notes now show on the website",
            ),
            fixed = listOf(),
        ),
        Entry(
            "0.65.7", "30 Nov",
            new = listOf(
                "Dossier tasks pause on company holidays too, like on your weekly off day (unless the task is set for off days)",
                "The office can now take a dossier task off for a single day, or stop it from a chosen day",
            ),
            fixed = listOf("\"Every 2 weeks\" dossier tasks now fall on the same weeks as the website's calendar (weeks run Saturday to Friday)"),
        ),
        Entry(
            "0.65.6", "30 Nov",
            new = listOf(
                "Notes, photos and voice notes you add to your own My task now also show on the website; a 🔒 Private task keeps them on this phone",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.65.5", "30 Nov",
            new = listOf(
                "A dossier task's note shows when you open its card, and when you pull its notification down; a 📝 note chip shows which cards have one",
            ),
            fixed = listOf(
                "Two monthly dossier tasks on different dates at the same time are no longer treated as a clash",
            ),
        ),
        Entry(
            "0.65.4", "29 Nov",
            new = listOf(),
            fixed = listOf(
                "A dossier task added after its time shows under today and can be ticked until 3 AM; left unticked, it is not counted as Missed that day",
            ),
        ),
        Entry(
            "0.65.3", "29 Nov",
            new = listOf(
                "The owner can let one more person set everyone's dossier from the website",
            ),
            fixed = listOf(),
        ),
        Entry(
            "0.65.2", "29 Nov",
            new = listOf(
                "The office can let a person give tasks to everyone in the team, owners too: their Team list then shows every person",
            ),
            fixed = listOf(),
        ),
        Entry(
            "0.65.1", "29 Nov",
            new = listOf(
                "My tasks lists and Follow-ups people now slide with your finger, and the line under the tab slides along",
                "Both tab rows look the same: the same height, the same badges and the same gaps",
            ),
            fixed = listOf(
                "Swipe works everywhere on the screen, also below a short list, and no longer stops after a few tabs",
            ),
        ),
        Entry(
            "0.65.0", "29 Nov",
            new = listOf(
                "Needs you lines on Home open their list with only those tasks, live, with a chip to clear it",
                "Follow-ups: a row of names under Open and Done; swipe left or right to change person. My tasks: swipe to change list",
                "A team task's new wording reaches the other phone, the website and search",
                "Edit a task you gave to someone outside the team: the team member's task is cancelled and your follow-up keeps its Timeline",
                "Contacts opens the phone's own Contacts app straight away",
                "Tighter spacing and the same text sizes on every screen, Settings pages too",
            ),
            fixed = listOf(
                "Undo after Done now really undoes it on the other phone too",
                "Reopen after Done opens the task again for the giver too",
                "My tasks cards no longer show \"No list\"",
            ),
        ),
        Entry(
            "0.64.0", "29 Nov",
            new = listOf(
                "Settings › New point for next meeting: note something to discuss and it waits in the next meeting with your name. Your points show below until the meeting handles them",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.63.2", "28 Nov",
            new = listOf(
                "Settings set by the office now show as grey rows with 🔒 after their name; tap one to see who set it",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.63.1", "28 Nov",
            new = listOf(
                "Settings › Task rules now also shows the office's Late reasons, right above Not done reasons, with a line on what each one is for",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.63.0", "28 Nov",
            new = listOf(
                "The office can now set any phone setting from the website: a setting marked 🔒 Locked takes the office's value and shows \"🔒 Set by your manager\"; everything else stays your own choice",
                "Locked settings keep working with no internet, after a restart and in battery saver",
                "Not done reasons can now be set by the office too",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.62.4", "28 Nov",
            new = listOf(
                "A full-screen popup now stops ringing after 1 minute if nobody reacts; the popup stays on screen",
                "New popup tone \"RB Soft Chime\", made for RB, is now everyone's popup tone (you can change it in Settings › Reminder style)",
                "Reminder style, full-screen time and repeat are now set by the office; you can still choose your own ringtones",
                "Website: Team › Access moved to Settings › Team rules and access, so every setting is in one place",
            ),
            fixed = listOf(
                "Popup ringtone \"Play once\" now really plays once (some phone ringtones kept looping), and vibrates only 3 times",
            ),
        ),
        Entry(
            "0.62.3", "28 Nov",
            new = listOf(
                "Plot files: new step popup shows the plot, the step name in big text, the deadline and who sent it",
            ),
            fixed = listOf(
                "Plot files: when several steps reach you at once, one popup now lists them all (before, only the last one showed)",
            ),
        ),
        Entry(
            "0.62.2", "28 Nov",
            new = listOf(
                "Plot files: a new step given to you rings full screen (Settings › Notifications › New plot step)",
                "Plot files: Heads-up before due can also be a full-screen popup",
            ),
            fixed = listOf(
                "Full-screen popups now also open on the lock screen when \"Display over other apps\" is off",
                "Plot files: Step due set to Off now really stays quiet",
                "Plot files: a new heads-up time from the office now applies to steps already on the phone",
                "New dossier task notifications now follow their own setting",
            ),
        ),
        Entry(
            "0.62.1", "27 Nov",
            new = emptyList(),
            fixed = listOf(
                "Task cards no longer jump when a count or time changes: chips keep the same width (e.g. ticking a plot checklist line)",
                "Plot files: an unticked line stays unticked; it no longer flicks back ticked for a moment",
            ),
        ),
        Entry(
            "0.62.0", "27 Nov",
            new = listOf(
                "Search bar at the top of Settings",
                "Quiet hours switch in Settings › Notifications (the office can lock it)",
                "📎 Attach in every Timeline: camera, gallery, files and WhatsApp; RB360 is in the phone's Share menu",
                "Plot files: Waiting for plot owner asks the reason and the day he will come, with a reminder that day",
                "Plot files: waiting gives back exactly the duty hours waited",
                "Plot files: lines marked 📷 need a photo before they can be ticked",
                "Voice typing 🎤 is on for everyone, Urdu first",
                "The website can see if each phone has its latest settings",
            ),
            fixed = listOf(),
        ),
        Entry(
            "0.61.1", "27 Nov",
            new = listOf(
                "When the office turns Text messages off, texts also leave the home lists, widgets, calendar, reviews and the morning summary",
                "Text info (sent, failed, replies, daily list) that comes after duty hours waits for the morning bundle",
            ),
            fixed = listOf(),
        ),
        Entry(
            "0.61.0", "27 Nov",
            new = listOf(
                "Team settings now come from the website and keep working with no internet: task rules, reminders and notifications",
                "Team notifications only come during your duty hours (30 min before to 1 hour after); the rest arrive as one in the morning",
                "Dossier and review reminders are full-screen popups set by the office; skipped dossier reminders show on the website",
                "Every full-screen popup has a Silence button, and the side buttons stop the sound",
                "Plot file steps ring full screen when due, with a heads-up before",
                "Urgent tasks with no deadline remind you a set number of times; a text goes only if the task never reached the phone",
                "Stuck now pauses the task until the giver answers; the Ask button is gone",
                "Settings › Task rules explains each rule for tasks you give and get",
                "After-call popup: only in duty hours, Close by itself and Hold to call",
                "Task lists on WhatsApp and SMS come in groups with bold headings; you pick which groups to send",
                "New sign-in screen for new phones, with a guest option for personal use",
                "Light look with small text, and Google Calendar shows only your own Gmail's calendars",
                "Cloud backup shows when it last worked and uploads after 2 days even when not charging",
            ),
            fixed = listOf(
                "Team reminders no longer come in the middle of the night",
            ),
        ),
        Entry(
            "0.60.3", "27 Nov",
            new = emptyList(),
            fixed = listOf(
                "\"Something went wrong last time\" no longer shows when the phone simply stopped a background check (\"Job was cancelled\")",
            ),
        ),
        Entry(
            "0.60.2", "25 Nov",
            new = emptyList(),
            fixed = listOf(
                "Signing out and signing in again with your Gmail now always works (it could say \"Gmail isn't added\")",
                "A phone number set or changed on the website now always reaches the Call and WhatsApp lists, whenever it is added",
            ),
        ),
        Entry(
            "0.60.1", "25 Nov",
            new = listOf(
                "The owner's own dossier is now also set on the website, like everyone else's. On the phone it is only seen and ticked",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.60.0", "25 Nov",
            new = listOf(
                "Dossier is now set on the website by the owner. On your phone you only see it and tick it (with photo proof, a reason if not done, and the star)",
                "When a dossier task is added, changed or removed for you, you get a notification and a card at the top of My tasks until you tap OK. Tasks you have not seen are marked NEW for the rest of the day",
                "Dossier tasks always show in time order, earliest first",
                "The list of late reasons is now edited on the website only. You still pick a reason on your phone as before",
            ),
            fixed = listOf(
                "Dossier tasks you made yourself and ones added on the phone by a manager were cleared on this update. The owner re-adds the real ones on the website",
            ),
        ),
        Entry(
            "0.59.1", "25 Nov",
            new = listOf(
                "The website's Team Performance page now also shows the owner's day, and follow-ups that have no time yet",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.59.0", "25 Nov",
            new = listOf(
                "The app always stays on the latest version: when a new one is out, the app asks you to update before you carry on",
                "Your follow-ups, Google meetings and Dossier days now show on the website's Team Performance page for the whole week",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.58.2", "24 Nov",
            new = listOf(
                "Plot files: one person can cover more than one job. Steps and Call lists for an \"Also does\" job on the website seat come to that person too",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.58.1", "24 Nov",
            new = emptyList(),
            fixed = listOf(
                "Plot files: a step given after closing time with 1 working day is now due at closing time the next working day, not the morning after",
            ),
        ),
        Entry(
            "0.58.0", "24 Nov",
            new = listOf(
                "New name and icon: the app is now RB360",
                "Notifications show the RB logo in the status bar",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.57.3", "24 Nov",
            new = emptyList(),
            fixed = listOf(
                "Team sign-in: when Google refuses the sign-in, the app now shows the real reason instead of \"Sign-in cancelled\"",
            ),
        ),
        Entry(
            "0.57.2", "24 Nov",
            new = listOf(
                "Return, Send back and Extend deadline: add voice notes and photos (camera or gallery, with the photo editor and a caption); they all go on the Timeline",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.57.1", "24 Nov",
            new = listOf(
                "Team list: each person's Google account photo shows once they have signed in",
                "Team: your timetable is named by its hours, for example 8 AM to 5 PM · Fri off",
                "Adding a number: only 11-digit mobile numbers starting with 03 are accepted",
            ),
            fixed = listOf(
                "Plot files: unticking a checklist item now shows at once, like ticking",
                "Plot files: due times use only Working hours or Working days from the sheet",
            ),
        ),
        Entry(
            "0.57.0", "23 Nov",
            new = listOf(
                "Team: sign in with Google and you are in, nothing to type. Your name, phone and place come from the website",
                "Team: a new team list, the same as the website chart, with search. Tap a person to call or WhatsApp them",
                "Working hours and weekly off day now come from your timetable on the website, and company holidays count as off",
            ),
            fixed = listOf(
                "Team: everyone's name is now the same on every phone (no more phone contact names or typed names)",
                "Team: if your manager changes your Gmail, the app asks you to sign in again with the new one",
            ),
        ),
        Entry(
            "0.56.4", "23 Nov",
            new = listOf(
                "Plot files: a step can now be given working hours (for example 2 hours) instead of days",
            ),
            fixed = listOf(
                "Plot files: a same-visit step is now due 2 hours after it opens, not at closing time",
                "Plot files: a same-day step that opens after 1 PM is now due at closing time of the next working day",
            ),
        ),
        Entry(
            "0.56.3", "22 Nov",
            new = emptyList(),
            fixed = listOf(
                "Timeline: a message you send now shows its ticks as soon as it reaches the server, not only after your next message",
                "Timeline: a message stuck on the clock now sends by itself after a few seconds, without closing the app",
            ),
        ),
        Entry(
            "0.56.2", "21 Nov",
            new = emptyList(),
            fixed = listOf(
                "Plot files: opening a new file now creates only the first step, not a later step that another step opens",
                "Restoring a backup no longer brings back an old unanswered \"Why not done\" window",
            ),
        ),
        Entry(
            "0.56.1", "21 Nov",
            new = listOf(
                "Plot files: a step that is waiting for the plot owner reminds you once every working day, with a Call button",
                "Plot files: when you are CC on a step (start, done or late), it shows in Follow-ups under PLOT FILES · CC, read-only, with a notification. Tap it to open the step's Timeline",
            ),
            fixed = listOf(
                "Plot files: staff now see the checklist on their plot step without opening Settings first",
            ),
        ),
        Entry(
            "0.56.0", "21 Nov",
            new = listOf(
                "Plot files: New plot file in Settings, right under your account (for the Front Desk and the app owner). It checks the plot number online, needs a 13-digit CNIC and 11-digit phone numbers, and gives Step 1 to the Front Desk",
                "Plot files: the app owner can save a test file and choose which roles get their real task; the rest come to the owner's phone",
                "Plot files: each plot step is a sand-coloured task with its checklist. Tap a line to tick it, tap ⓘ to see how to do it in English or Urdu. Done opens only when every line is ticked, and the next step goes to the next person by itself",
                "Plot files: Return with a reason, Waiting for plot owner, and Call / WhatsApp that always shows who you are calling first. Every call is written on the task's Timeline",
                "My tasks: a Plot files tab, shown when you have plot steps",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.55.1", "14 Nov",
            new = listOf(
                "Person page: the four counts at the top (Pending, Overdue, Delayed, Done) are gone; that report is on the web app",
            ),
            fixed = listOf(
                "Send list now and the automatic daily lists now include every pending task of the person: late ones first, then tasks with no time yet, then the scheduled ones",
                "A team member's daily list now covers all of their numbers, like their person page",
            ),
        ),
        Entry(
            "0.55.0", "14 Nov",
            new = listOf(
                "Person page: tasks with no time yet now show under their person, in a No time yet group. Pending is ordered Late, No time yet, Scheduled, with small chips to show one group",
                "Follow-ups filtered to one person: that person's No time yet tasks show on top",
                "Urgent task with no deadline: a reminder to both people every 2 working hours until a deadline is set (change it in Settings > Team). If it was opened, one text goes after 2 reminders",
                "The message bar in every Timeline and the Help chat now looks the same as WhatsApp: one slim row with @ and the camera inside the box",
            ),
            fixed = listOf(
                "Pick a name after @: the cursor now goes after the name, the name shows in blue, and one delete key press removes all of it",
                "The message bar no longer disappears or leaves a gap above the keyboard when the @ list opens",
            ),
        ),
        Entry(
            "0.54.0", "11 Nov",
            new = listOf(
                "@ in a Timeline now works like WhatsApp: a small list of team members slides up above the message box and the chat stays visible",
                "The list narrows as you type after the @; tap a name to put it in your message, then type @ again to add more people",
                "Sending the message asks everyone tagged to help; they see the task's whole history and can reply",
                "Photo editor: pinch with two fingers to zoom in and move around, double-tap to fit the photo again, or use the + and − buttons; your marks stay in place",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.53.1", "11 Nov",
            new = listOf(
                "Photo editor: line thickness and colour are now two slim sliders under the picture, so they no longer cover the drawing area",
            ),
            fixed = listOf(
                "Photo editor: the tool bar and Done no longer hide under the phone's navigation buttons",
                "Photo editor: the thickness slider now makes the line thicker when you move it towards Thick",
            ),
        ),
        Entry(
            "0.53.0", "11 Nov",
            new = listOf(
                "Ask a team member for help on any task: in its Timeline type @ (or tap the @ button) and pick a person",
                "The helper sees the task's whole history (private notes stay on your phone) and can reply, but not change the task",
                "New 🤝 Helping list in My tasks: tasks you were asked to help with and tasks you asked help for",
                "When the owner wrote last and you have not answered, it shows red on Home like Ask and Stuck",
                "The helper presses ✓ Solved and leaves with a line on the thread; an @mention brings them back",
                "Marking the task Done ends the help for everyone",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.52.0", "11 Nov",
            new = listOf(
                "Photo editor: every photo you take or pick opens in a WhatsApp-style editor before it is used",
                "Draw with Pen, Arrow, Line, Circle, Box and Mark (highlighter), add a measurement with Size, or type text (Bold, Box)",
                "Colour slider on the right, thickness slider on the left; tap a mark to select it, drag the dots to resize, drag it to move, drag it to the bin to delete",
                "Hold an end dot of an arrow, line or measurement and a magnifier shows the exact spot under your finger",
                "Crop and rotate with Free, Square, 4:3 and 16:9",
                "Pick several photos from the gallery at once where photos are added to a task or note",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.51.0", "10 Nov",
            new = listOf(
                "After saving a new task or follow-up, its window shrinks into a slim \"✓ Saved · View · Edit\" bar, also over other apps after a call or from a widget",
                "Review session: ◀ Prev and Next ▶ beside Skip, to go back to tasks you already handled (done ones can be reopened)",
                "Review session: the card on top is now the real task card, with its banner, urgent colour, chips and ticks; tap it to open its Timeline",
                "Review session: Move to Follow-ups and Remove time on the card",
                "Review session: one person's tasks come together inside each part, with \"1 of 3\" on the card",
            ),
            fixed = listOf(
                "Editing an overdue task no longer makes it ring straight away",
                "A task sent back as \"Not done yet\" is no longer marked Done again by itself",
                "Only tasks that are really late come into Review",
                "No signal no longer shows \"Something went wrong\"; a real problem shows at most once a day",
                "Answering a deadline request clears \"Extended N×\" from Needs you",
                "A follow-up can no longer have two open calls; old doubles are joined into one",
                "A new task you tap no longer jumps away in the list",
                "Search and Show in list now scroll to the task and outline it, also tasks with no time",
            ),
        ),
        Entry(
            "0.50.1", "7 Nov",
            new = emptyList(),
            fixed = listOf(
                "The \"why was it late?\" sheet now closes when you save, and Back closes it cleanly without freezing the app",
                "If you close the sheet with Back it waits until the next time the app starts instead of coming back straight away; an unanswered one is dropped after a week",
            ),
        ),
        Entry(
            "0.50.0", "1 Nov",
            new = listOf(
                "\"See how my people are doing\": when the owner switches it on for you, your team page shows how many tasks are late and how many are due today for the people you gave tasks to",
                "\"Edit late-reason list\": when the owner switches it on for you, you can add, retire and bring back late reasons from the phone",
                "Reading reminders: the phone reminds you the day before and on the last day of your reading deadline, then once a day while it is overdue, until everything on your reading list is read",
                "Settings › Backup › Cloud backup: restore from any of the last 7 nights saved in the cloud",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.49.3", "1 Nov",
            new = listOf("The person who runs the app is now shown as \"App owner\" next to their own designation (for example \"GM · App owner\"), and everyone else shows their designation"),
            fixed = listOf("A person with the app-owner role is no longer labelled \"Owner\" when the company's real owners are above them"),
        ),
        Entry(
            "0.49.2", "1 Nov",
            new = listOf("Your Google Calendar meetings for today are shared with the team account, for the website's Day calendar (only the calendars you switched on)"),
            fixed = emptyList(),
        ),
        Entry(
            "0.49.1", "1 Nov",
            new = listOf(
                "Signing out of the team saves everything online and clears the phone; signing in again, here or on a new phone, brings it all back (call recordings stay on the phone)",
                "Your manager sees \"Signed out\" when you sign out of the team, until you sign in again",
            ),
            fixed = listOf(
                "Joining the team again after being removed or after a waiting request now works",
                "Signing out of the team shows you as offline straight away",
            ),
        ),
        Entry(
            "0.49.0", "1 Nov",
            new = listOf(
                "Join the team with your official Gmail: you are placed in your seat and get the access your designation gives",
                "Buttons the owner switched off for you are hidden",
                "Documents: your job description, SOPs and work rules, with Read and Need training",
                "Nightly backup also goes to the team account when the phone is charging",
            ),
            fixed = listOf("Someone removed from the team is signed out of it on the phone"),
        ),
        Entry(
            "0.48.1", "1 Nov",
            new = listOf("A meeting task the owner gives himself closes as soon as he marks it Done"),
            fixed = emptyList(),
        ),
        Entry(
            "0.48.0", "1 Nov",
            new = listOf(
                "When a date moves, more time is asked, or a task is done after its date, one tap tells why (the reasons come from the owner's list)",
                "Your tasks (except Private ones) are shared with the owner for team meetings, with their dates, moves and reasons",
                "Tasks agreed in a team meeting show a 🤝 Meeting label",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.47.0", "31 Oct",
            new = listOf(
                "On-time mark on every finished team task: On time, or how late it was, measured against the first deadline, with how often it was extended",
                "Your own My tasks get the mark too (not Private ones): the first time you set is the promise, and every move later is counted",
                "Own tasks without a time show No date",
            ),
            fixed = emptyList(),
        ),
        Entry(
            "0.46.2", "31 Oct",
            new = emptyList(),
            fixed = listOf(
                "A task given to you shows Done, Deadline and My reminder in Needs you and the review session, without Call and WhatsApp",
                "Your reminder is set after your deadline, so the task stays in To schedule until both are set",
                "A task that asks for a photo can't be ticked off without it, and Not done yet asks for a new photo",
            ),
        ),
        Entry(
            "0.46.1", "31 Oct",
            new = listOf("The app now starts at Small size for anyone who never changed Display size"),
            fixed = listOf(
                "A task given to a team member waits in his To schedule until he sets his own reminder",
                "Not done yet clears his old reminder, so he sets it again",
            ),
        ),
        Entry(
            "0.46.0", "30 Oct",
            new = listOf("What's new page in Settings: see what changed in each version"),
            fixed = emptyList(),
        ),
        Entry(
            "0.45.7", "30 Oct",
            new = emptyList(),
            fixed = listOf("One person shows under one name everywhere, even if tasks were typed with different names"),
        ),
        Entry(
            "0.45.6", "30 Oct",
            new = listOf("Tasks waiting on someone's deadline now show in To schedule"),
            fixed = listOf("Fixes to the Not done flow", "Chips are one size everywhere"),
        ),
        Entry(
            "0.45.0", "30 Oct",
            new = listOf("Voice notes: play, pause, resume and faster playback", "One timeline per task"),
            fixed = listOf("Deleted messages show like in WhatsApp"),
        ),
    )

    val recent: List<Entry> get() = entries.take(SHOWN)
}

/** The What's new page, opened from the version bubble at the end of Settings. */
@Composable
fun WhatsNewScreen(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    SettingsPage(title = "What's new", onBack = onBack) {
        ChangeLog.recent.forEachIndexed { i, e ->
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row {
                        Text("Version ${e.version}", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        Text(e.date, fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                    if (e.new.isNotEmpty()) ChangeGroup("NEW", cs.secondary, e.new)
                    if (e.fixed.isNotEmpty()) ChangeGroup("FIXED", cs.primary, e.fixed)
                }
            }
        }
    }
}

@Composable
private fun ChangeGroup(title: String, color: androidx.compose.ui.graphics.Color, lines: List<String>) {
    Spacer(Modifier.height(10.dp))
    Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color, letterSpacing = 0.5.sp)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        lines.forEach { Text("•  $it", fontSize = 14.sp) }
    }
}
