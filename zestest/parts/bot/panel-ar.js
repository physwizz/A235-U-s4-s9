// Arabic wording for the Telegram control panel

// ===== Arabic for the Telegram control panel =====
// The owner's panel texts (menus, switches, hints) were written in English. When the bot language is Arabic they are
// translated here, line by line, right before they are sent or edited. A line with no match (a name, a number, text the
// owner wrote) goes through unchanged, so nothing can break if a text is not in the table.
// {x} = a value taken from the English line, ~s = an optional plural "s".
const PANEL_AR = [
    ["📣 Publish & alerts", "📣 النشر والإشعارات"],
    ["🛡 Moderation", "🛡 الإشراف"],
    ["⭐ Community", "⭐ المجتمع"],
    ["⚙️ Site & team", "⚙️ الموقع والفريق"],
    ["🧩 More tools", "🧩 أدوات تانية"],
    ["🎉 Auto release posts", "🎉 نشر الإصدارات تلقائي"],
    ["📈 Weekly leaderboard", "📈 لوحة المتصدرين الأسبوعية"],
    ["🛡 Protection", "🛡 الحماية"],
    ["⚠️ Warnings", "⚠️ التحذيرات"],
    ["🛡 Admin log", "🛡 سجل الإدارة"],
    ["💬 Support", "💬 الدعم"],
    ["⭐ Points & activity", "⭐ النقاط والنشاط"],
    ["🎲 Games & rewards", "🎲 ألعاب وجوايز"],
    ["🎉 Auto posts", "🎉 النشر التلقائي"],
    ["⏸ Turn off", "⏸ إيقاف"],
    ["▶️ Turn on", "▶️ تشغيل"],
    ["🔄 Refresh", "🔄 تحديث"],
    ["⚙️ Counting & auto report: {v}", "⚙️ العدّ والتقرير التلقائي: {v}"],
    ["📅 Full report sent to you privately every {d} at 20:00 (Cairo time).", "📅 التقرير الكامل بيتبعتلك في الخاص كل يوم {d} الساعة 20:00 (بتوقيت القاهرة)."],
    ["👥 Members can check their own rank with /top (this week) and /alltop (all time): {v}", "👥 الأعضاء يقدروا يشوفوا ترتيبهم بـ /top (الأسبوع) و/alltop (طول الوقت): {v}"],
    ["⏸ Counting is paused: messages are not being recorded.", "⏸ العدّ متوقف: الرسائل مش بتتسجل."],
    ["📅 Day: {d}", "📅 اليوم: {d}"],
    ["👥 Members /top: {v}", "👥 /top للأعضاء: {v}"],
    ["🏆 All-time", "🏆 طول الوقت"],
    ["📨 Send report now", "📨 ابعت التقرير دلوقتي"],
    ["☝️ All-time leaderboard.", "☝️ لوحة المتصدرين طول الوقت."],
    ["☝️ Weekly leaderboard sent.", "☝️ اتبعت لوحة المتصدرين الأسبوعية."],
    ["📈 Weekly leaderboard — {t}", "📈 لوحة المتصدرين الأسبوعية — {t}"],
    ["💬 Messages: {n}", "💬 الرسائل: {n}"],
    ["👥 Active members: {n}", "👥 الأعضاء النشطين: {n}"],
    ["➕ Joined: {a}    ➖ Left: {b}", "➕ دخلوا: {a}    ➖ خرجوا: {b}"],
    ["⏰ Busiest hour: {h} (Cairo)", "⏰ أنشط ساعة: {h} (بتوقيت القاهرة)"],
    ["No messages counted yet. Counting starts from the moment this feature is on and the bot is in the group.", "لسه مفيش رسايل متعدّة. العدّ بيبدأ من لحظة تشغيل الميزة ودخول البوت الجروب."],
    ["🏆 Most active members this week", "🏆 أنشط الأعضاء الأسبوع ده"],
    ["❤️ Most reacted messages this week", "❤️ أكتر رسايل ريأكشنات الأسبوع ده"],
    ["🏆 All-time leaderboard — {t}", "🏆 لوحة المتصدرين طول الوقت — {t}"],
    ["No messages counted yet.", "لسه مفيش رسايل متعدّة."],
    ["Since {d} • {n} messages • {m} members", "من {d} • {n} رسالة • {m} عضو"],
    ["🧠 Quiz points", "🧠 نقاط الكويز"],
    ["The bot is not in any group yet. Add it to your group and make it an admin.", "البوت لسه مش في أي جروب. ضيفه لجروبك وخليه أدمن."],
    ["🎉 Auto release posts: {v}", "🎉 نشر الإصدارات تلقائي: {v}"],
    ["When you add a new ROM release (from this bot or the web admin panel) it is posted automatically with the cover image and a ⬇️ Download button. Old releases are never re-posted.", "أول ما تضيف إصدار روم جديد (من البوت ده أو من لوحة الويب) بيتنشر لوحده مع صورة الغلاف وزرار ⬇️ تحميل. الإصدارات القديمة عمرها ما بتتنشر تاني."],
    ["📣 Channel: {v} ({c})", "📣 القناة: {v} ({c})"],
    ["👥 Groups: {v} ({n} group~s where the bot is)", "👥 الجروبات: {v} ({n} جروب فيها البوت)"],
    ["Tip: use 👁 Preview first to see exactly what will be posted.", "نصيحة: استخدم 👁 معاينة الأول عشان تشوف بالظبط هيتنشر إيه."],
    ["📣 Channel: {v}", "📣 القناة: {v}"],
    ["👥 Groups: {v}", "👥 الجروبات: {v}"],
    ["👁 Preview (to me)", "👁 معاينة (ليا)"],
    ["🚀 Post latest now", "🚀 انشر آخر إصدار دلوقتي"],
    ["✅ Turned on. Existing releases will not be posted, only new ones from now on.", "✅ اتشغّل. الإصدارات الموجودة مش هتتنشر، الجداد بس من دلوقتي."],
    ["No releases yet.", "لسه مفيش إصدارات."],
    ["👁 This is how the latest release (“{n}”) would be posted:", "👁 كده هيتنشر آخر إصدار («{n}»):"],
    ["Preview only. Nothing was posted to the channel or groups.", "معاينة بس. مفيش حاجة اتنشرت في القناة أو الجروبات."],
    ["Both Channel and Groups are OFF. Turn one on first.", "القناة والجروبات الاتنين مقفولين. شغّل واحد الأول."],
    ["✅ Posted to: {x}", "✅ اتنشر في: {x}"],
    ["Post the latest release now to the selected places (channel / groups)?", "تنشر آخر إصدار دلوقتي في الأماكن المختارة (القناة / الجروبات)؟"],
    ["⚠️ Warnings & moderation commands", "⚠️ التحذيرات وأوامر الإشراف"],
    ["Warnings before action: {n}", "عدد التحذيرات قبل الإجراء: {n}"],
    ["When the limit is reached: {a}", "لما يوصل للحد: {a}"],
    ["Mute before that: {a}", "الكتم قبل كده: {a}"],
    ["Commands (group admins only — reply to the member's message, or add their numeric ID):", "الأوامر (لأدمنز الجروب بس — ردّ على رسالة العضو، أو اكتب الـ ID بتاعه):"],
    ["/warn 3 (rule number) • /warn [reason] • /unwarn • /warns • /resetwarns", "/warn 3 (رقم القاعدة) • /warn [السبب] • /unwarn • /warns • /resetwarns"],
    ["/mute [30m|2h|1d] [reason] • /unmute", "/mute [30m|2h|1d] [السبب] • /unmute"],
    ["/ban [reason] • /unban", "/ban [السبب] • /unban"],
    ["/warns with no reply shows your own warnings (any member).", "/warns من غير ردّ بيعرض تحذيراتك انت (أي عضو)."],
    ["Every action is also sent to the 🛡 Admin log. The bot must be an admin with ban/restrict permission.", "كل إجراء بيتبعت كمان لـ 🛡 سجل الإدارة. لازم البوت يكون أدمن وعنده صلاحية الحظر والتقييد."],
    ["Limit: {n}", "الحد: {n}"],
    ["Action: {a} (tap to switch)", "الإجراء: {a} (دوس للتبديل)"],
    ["Mute length: {d} (tap to change)", "مدة الكتم: {d} (دوس للتغيير)"],
    ["🛡 Admin log: {v}", "🛡 سجل الإدارة: {v}"],
    ["📍 Log channel: {c}", "📍 قناة السجل: {c}"],
    ["Every ban, kick, unban, mute, unmute and admin change in your groups is sent to the log channel, with who did it and when.", "كل حظر وطرد وفك حظر وكتم وفك كتم وتغيير في الأدمنز في جروباتك بيتبعت لقناة السجل، مع مين عمله وامتى."],
    ["Deleted messages: Telegram does not tell bots about deletions, so the log records deletions made with /del (an admin replies to a message with /del).", "الرسائل المحذوفة: تيليجرام مش بيبلّغ البوتات بالحذف، فالسجل بيسجّل الحذف اللي بيتم بـ /del بس (الأدمن بيردّ على الرسالة بـ /del)."],
    ["Needs: the bot is an admin in the group (to see these events) and an admin in the log channel (to post).", "المطلوب: البوت يكون أدمن في الجروب (عشان يشوف الأحداث دي) وأدمن في قناة السجل (عشان ينشر)."],
    ["📍 Set log channel", "📍 تحديد قناة السجل"],
    ["Bans & kicks", "الحظر والطرد"],
    ["Mutes", "الكتم"],
    ["Warnings", "التحذيرات"],
    ["Admin changes", "تغييرات الأدمنز"],
    ["/del deletions", "حذف /del"],
    ["🧪 Send test", "🧪 ابعت تجربة"],
    ["⚠️ Set the log channel first.", "⚠️ حدد قناة السجل الأول."],
    ["⚠️ Turn the log on and set a channel first.", "⚠️ شغّل السجل وحدد قناة الأول."],
    ["🧪 Test sent. Check your log channel.", "🧪 اتبعتت تجربة. بص على قناة السجل."],
    ["📍 Forward any message from your log channel here, or send its @username / numeric ID.", "📍 حوّل أي رسالة من قناة السجل هنا، أو ابعت @username بتاعها أو الـ ID."],
    ["The bot must already be an admin of that channel.", "لازم البوت يكون أدمن في القناة دي قبل كده."],
    ["❌ Forward a message from the log channel, or send its @username / numeric ID.", "❌ حوّل رسالة من قناة السجل، أو ابعت @username أو الـ ID بتاعها."],
    ["❌ I can't find that chat. Add the bot there as an admin first, then try again.", "❌ مش لاقي الشات ده. ضيف البوت هناك كأدمن الأول وجرّب تاني."],
    ["❌ The bot can't post there. Make it an admin with the “Post messages” permission.", "❌ البوت مش قادر ينشر هناك. خليه أدمن وفعّل له صلاحية «نشر الرسائل»."],
    ["✅ Log channel saved: {t}", "✅ اتحفظت قناة السجل: {t}"],
    ["The admin log is ON.", "سجل الإدارة شغال."],
    ["🛡 Protection (tap to turn on / off)", "🛡 الحماية (دوس للتشغيل / الإيقاف)"],
    ["🌊 More than {a} messages in {b} s: muted for {c}.", "🌊 أكتر من {a} رسالة في {b} ثانية: كتم لمدة {c}."],
    ["🚨 More than {a} joins in {b} min: new joins removed for {c} min (/unlock).", "🚨 أكتر من {a} انضمام في {b} دقيقة: الانضمام الجديد بيتشال لمدة {c} دقيقة (/unlock)."],
    ["🔗 Messages with blocked domains are deleted. Your list (here in private): /blocklink • /unblocklink • /blocklist", "🔗 الرسائل اللي فيها دومينات محظورة بتتمسح. قايمتك (هنا في الخاص): /blocklink • /unblocklink • /blocklist"],
    ["🔍 You get a private alert for a new member with no username and no photo.", "🔍 بيجيلك تنبيه في الخاص لما يدخل عضو جديد من غير يوزر ولا صورة."],
    ["⌛ Each warning is removed 30 days after it was given.", "⌛ كل تحذير بيتشال بعد 30 يوم من إعطائه."],
    ["In the group (admins, reply to a message): /trust • /untrust • /trusted • /restorewarns", "في الجروب (للأدمنز، ردّ على رسالة): /trust • /untrust • /trusted • /restorewarns"],
    ["The bot must be a group admin with “Delete messages” and “Ban users”. After an update, send /menu once. Changes take up to a minute.", "لازم البوت يكون أدمن في الجروب وعنده صلاحيتي «حذف الرسائل» و«حظر الأعضاء». بعد أي تحديث ابعت /menu مرة. التغييرات بتاخد لحد دقيقة."],
    ["🌊 Anti-flood", "🌊 منع الإغراق"],
    ["🚨 Raid lock", "🚨 قفل الهجمات"],
    ["🧽 Delete join/leave/pin notices", "🧽 مسح إشعارات الدخول/الخروج/التثبيت"],
    ["🔗 Link check", "🔗 فحص الروابط"],
    ["🔍 New member check", "🔍 فحص الأعضاء الجداد"],
    ["⌛ Warnings expire (30 days)", "⌛ التحذيرات بتنتهي (30 يوم)"],
    ["⭐ Points & activity (tap to turn on / off)", "⭐ النقاط والنشاط (دوس للتشغيل / الإيقاف)"],
    ["🏅 1 message = 1 point, 1 helper point = {n} points.", "🏅 رسالة واحدة = نقطة، ونقطة مساعدة = {n} نقاط."],
    ["Newcomer: 0+ → Active: 100+ → VIP: 500+", "جديد: 0+ → نشيط: 100+ → VIP: 500+"],
    ["🔥 Active {n} days in a row earns a ⭐ on the card.", "🔥 النشاط {n} أيام ورا بعض بيجيب ⭐ على الكارت."],
    ["🤝 Reply “thanks”, “شكرا” or 👍 to a message: its writer gets a helper point (once an hour per pair).", "🤝 لما تردّ بـ «thanks» أو «شكرا» أو 👍 على رسالة: كاتبها بياخد نقطة مساعدة (مرة في الساعة لكل اتنين)."],
    ["🪪 /me: any member sees their card.", "🪪 /me: أي عضو يشوف الكارت بتاعه."],
    ["🔎 /info (admins, reply to a message or add the ID): the member's record.", "🔎 /info (للأدمنز، ردّ على رسالة أو اكتب الـ ID): سجل العضو."],
    ["Changes take up to a minute.", "التغييرات بتاخد لحد دقيقة."],
    ["🏅 Points & levels", "🏅 النقاط والمستويات"],
    ["🎉 Level-up messages", "🎉 رسائل رفع المستوى"],
    ["🔥 Daily streak", "🔥 النشاط اليومي المتواصل"],
    ["🤝 Helper karma", "🤝 نقاط المساعدة"],
    ["🪪 /me card", "🪪 كارت /me"],
    ["🔎 /info for admins", "🔎 /info للأدمنز"],
    ["🎲 Games & rewards (tap to turn on / off)", "🎲 ألعاب وجوايز (دوس للتشغيل / الإيقاف)"],
    ["❓ Daily question: posted at {h}:00 (Cairo). First correct answer gets 1 point.", "❓ سؤال اليوم: بيتنشر الساعة {h}:00 (بتوقيت القاهرة). أول إجابة صح بتاخد نقطة."],
    ["🎮 Admins start a game in the group: /quiz 5 • /endquiz. Anyone: /quiztop", "🎮 الأدمنز بيبدأوا لعبة في الجروب: /quiz 5 • /endquiz. أي حد: /quiztop"],
    ["👑 Member of the week: {d} at 20:00 (day is set in 📈 Weekly leaderboard).", "👑 عضو الأسبوع: يوم {d} الساعة 20:00 (اليوم بيتحدد من 📈 لوحة المتصدرين الأسبوعية)."],
    ["🎁 Gift: 1st of the month at 18:00, random pick from the 10 most active (last 28 days).", "🎁 الهدية: أول كل شهر الساعة 18:00، اختيار عشوائي من أنشط 10 (آخر 28 يوم)."],
    ["Prize: {p}", "الجايزة: {p}"],
    ["❤️ The 3 most reacted messages appear in /top and the weekly report.", "❤️ أكتر 3 رسايل ريأكشنات بتظهر في /top والتقرير الأسبوعي."],
    ["Admins are not picked for the week or the gift.", "الأدمنز مش بيتختاروا لعضو الأسبوع ولا للهدية."],
    ["Questions: {a} built in, {b} yours. Here in private: /addq • /questions • /delq", "الأسئلة: {a} جاهزة، و{b} بتاعتك. هنا في الخاص: /addq • /questions • /delq"],
    ["❓ Daily question", "❓ سؤال اليوم"],
    ["🎮 Quiz game (/quiz)", "🎮 لعبة الكويز (/quiz)"],
    ["👑 Member of the week", "👑 عضو الأسبوع"],
    ["🎁 Monthly gift draw", "🎁 سحب الهدية الشهري"],
    ["❤️ Reaction ranking", "❤️ ترتيب الريأكشنات"],
    ["🕖 Question time: {h}:00 (tap)", "🕖 وقت السؤال: {h}:00 (دوس)"],
    ["✏️ Prize text", "✏️ نص الجايزة"],
    ["❓ Post question now", "❓ انشر سؤال دلوقتي"],
    ["👑 Post member now", "👑 انشر عضو الأسبوع دلوقتي"],
    ["🎁 Draw gift now", "🎁 اسحب الهدية دلوقتي"],
    ["✅ Posted in {n} group~s.", "✅ اتنشر في {n} جروب."],
    ["⚠️ Nothing was posted: no group, no counted messages yet, or the bot is not an admin.", "⚠️ مفيش حاجة اتنشرت: مفيش جروب، أو لسه مفيش رسايل متعدّة، أو البوت مش أدمن."],
    ["Post a new question in your groups now?", "تنشر سؤال جديد في جروباتك دلوقتي؟"],
    ["Post the member of the week in your groups now?", "تنشر عضو الأسبوع في جروباتك دلوقتي؟"],
    ["Draw the gift winner in your groups now?", "تسحب الفايز بالهدية في جروباتك دلوقتي؟"],
    ["🎁 Write the prize text.", "🎁 اكتب نص الجايزة."],
    ["✅ Prize saved.", "✅ اتحفظت الجايزة."],
    ["💬 Support (tap to turn on / off)", "💬 الدعم (دوس للتشغيل / الإيقاف)"],
    ["📮 Members send /feedback to me in private: you get the text without a name.", "📮 الأعضاء بيبعتولي /feedback في الخاص: بيوصلك النص من غير اسم."],
    ["🚩 Reply to a message with /report: you get it here with action buttons.", "🚩 ردّ على أي رسالة بـ /report: بتوصلك هنا مع أزرار إجراءات."],
    ["🎫 /ticket in private opens a numbered ticket. Answer with ✍️ Reply, or reply to its message.", "🎫 /ticket في الخاص بيفتح تذكرة مرقمة. جاوب بزرار ✍️ ردّ، أو ردّ على رسالتها."],
    ["⏰ A member's question (with ? or ؟) with no reply for 2 hours is sent to you (checked hourly).", "⏰ سؤال العضو (فيه ؟ أو ?) لو مفيش حد ردّ عليه لمدة ساعتين بيتبعتلك (بيتفحص كل ساعة)."],
    ["💤 /away 3d note • /back (you and group admins).", "💤 /away 3d ملاحظة • /back (ليك ولأدمنز الجروب)."],
    ["Open tickets: {n}", "التذاكر المفتوحة: {n}"],
    ["Your status: away until {t}", "حالتك: غايب لحد {t}"],
    ["Your status: here", "حالتك: موجود"],
    ["📮 Anonymous feedback", "📮 فيدباك من غير اسم"],
    ["🎫 Support tickets", "🎫 تذاكر الدعم"],
    ["⏰ Unanswered question alert", "⏰ تنبيه الأسئلة من غير ردّ"],
    ["💤 Away replies", "💤 ردود الغياب"],
    ["✅ I am back", "✅ رجعت"],
    ["💤 Away 1 day", "💤 غايب يوم"],
    ["3 days", "3 أيام"],
    ["7 days", "7 أيام"],
    ["ℹ️ Ticket not found.", "ℹ️ التذكرة مش موجودة."],
    ["🎫 Ticket {n} — {m} • {s}", "🎫 تذكرة {n} — {m} • {s}"],
    ["🛡 You: {t}", "🛡 انت: {t}"],
    ["👤 Member: {t}", "👤 العضو: {t}"],
    ["✍️ Reply", "✍️ ردّ"],
    ["✅ Close", "✅ إغلاق"],
    ["✍️ Write your answer for ticket {n}.", "✍️ اكتب ردّك على التذكرة {n}."],
    ["ℹ️ Ticket #{n} was not found.", "ℹ️ التذكرة #{n} مش موجودة."],
    ["❌ Not delivered: {r}", "❌ ماوصلتش: {r}"],
    ["✅ Sent to the member (ticket #{n}).", "✅ اتبعتت للعضو (تذكرة #{n})."],
    ["ℹ️ Ticket #{n} is already closed.", "ℹ️ التذكرة #{n} مقفولة بالفعل."],
    ["✅ Ticket #{n} closed.", "✅ اتقفلت التذكرة #{n}."],
    ["🎫 Open tickets:", "🎫 التذاكر المفتوحة:"],
    ["No open tickets.", "مفيش تذاكر مفتوحة."],
    ["🚩 Report", "🚩 بلاغ"],
    ["🚩 <b>Report</b>", "🚩 <b>بلاغ</b>"],
    ["💬 Group: {g}", "💬 الجروب: {g}"],
    ["🙋 By: {x}", "🙋 من: {x}"],
    ["👤 Against: {x}", "👤 ضد: {x}"],
    ["📝 Reason: {x}", "📝 السبب: {x}"],
    ["✉️ Message: <i>{x}</i>", "✉️ الرسالة: <i>{x}</i>"],
    ["🗑 Delete", "🗑 مسح"],
    ["✅ Ignore", "✅ تجاهل"],
    ["🔇 Mute 1h", "🔇 كتم ساعة"],
    ["🚫 Ban", "🚫 حظر"],
    ["✅ Done", "✅ تم"],
    ["⌛ This report is already handled or expired.", "⌛ البلاغ ده اتعالج قبل كده أو انتهت صلاحيته."],
    ["✅ Closed.", "✅ اتقفل."],
    ["⚠️ This sender cannot be muted or banned from here.", "⚠️ مش ينفع كتم أو حظر المُرسل ده من هنا."],
    ["❌ Telegram refused: {e}", "❌ تيليجرام رفض: {e}"],
    ["🗑 Message deleted.", "🗑 اتمسحت الرسالة."],
    ["🔇 Muted for 1 hour.", "🔇 اتكتم ساعة."],
    ["🚫 Banned.", "🚫 اتحظر."],
    ["🧩 More tools (tap to turn on / off)", "🧩 أدوات تانية (دوس للتشغيل / الإيقاف)"],
    ["📢 Required channel: {c}", "📢 القناة المطلوبة: {c}"],
    ["🌐 Site: {c}", "🌐 الموقع: {c}"],
    ["🧠 Weekly topics: {d} 20:00 (also posted in the group)", "🧠 مواضيع الأسبوع: {d} 20:00 (بتتنشر كمان في الجروب)"],
    ["🧠 Weekly topics: {d} 20:00", "🧠 مواضيع الأسبوع: {d} 20:00"],
    ["🤖 AI for summaries: {s}", "🤖 الذكاء الاصطناعي للتلخيص: {s}"],
    ["Commands: /audit /health (you) • /old /donate /supporters /app /tldr (everyone) • /invite /sources (group admins)", "الأوامر: /audit /health (ليك) • /old /donate /supporters /app /tldr (للكل) • /invite /sources (لأدمنز الجروب)"],
    ["The two summaries keep short text samples of group messages for up to 9 days.", "التلخيصين بيحتفظوا بعينات نص قصيرة من رسايل الجروب لحد 9 أيام."],
    ["📋 Audit log", "📋 سجل الأوامر"],
    ["📢 Forced join", "📢 اشتراك إجباري"],
    ["💝 Donations", "💝 التبرعات"],
    ["📱 Mini App", "📱 ميني آب"],
    ["🔗 Invite links", "🔗 روابط الدعوة"],
    ["🩺 Downtime", "🩺 مراقبة التوقف"],
    ["🧠 Weekly topics", "🧠 مواضيع الأسبوع"],
    ["📋 View log", "📋 عرض السجل"],
    ["💝 Supporters", "💝 الداعمين"],
    ["🩺 Status", "🩺 الحالة"],
    ["🔗 Sources", "🔗 المصادر"],
    ["📢 Set channel", "📢 تحديد القناة"],
    ["🌐 Site URL", "🌐 رابط الموقع"],
    ["Post in group", "نشر في الجروب"],
    ["🧠 Preview summary", "🧠 معاينة الملخص"],
    ["⚠️ Set the channel first (📢 Set channel).", "⚠️ حدد القناة الأول (📢 تحديد القناة)."],
    ["⚠️ Telegram refused: {e}. The site URL must start with https://", "⚠️ تيليجرام رفض: {e}. لازم رابط الموقع يبدأ بـ https://"],
    ["⚠️ Set the site URL first.", "⚠️ حدد رابط الموقع الأول."],
    ["⚠️ Turned on, but the AI binding is missing: it will not work until you add it.", "⚠️ اتشغّل، بس ربط الذكاء الاصطناعي ناقص: مش هيشتغل لحد ما تضيفه."],
    ["📋 Last commands", "📋 آخر الأوامر"],
    ["No commands recorded yet.", "لسه مفيش أوامر متسجلة."],
    ["💝 Supporters ({n})", "💝 الداعمين ({n})"],
    ["No supporters yet. Be the first: /donate", "لسه مفيش داعمين. كن الأول: /donate"],
    ["…and {n} more", "…و{n} كمان"],
    ["Thank you! Want to join them? /donate", "شكرًا ليكم! عايز تنضم لهم؟ /donate"],
    ["➕ New source link", "➕ رابط مصدر جديد"],
    ["No named links yet. In the group (admins): /invite youtube", "لسه مفيش روابط مسمّاة. في الجروب (للأدمنز): /invite youtube"],
    ["🔗 Where new members came from ({n} joins)", "🔗 الأعضاء الجداد جُم منين ({n} انضمام)"],
    ["{x} — {j} joins (since {d})", "{x} — {j} انضمام (من {d})"],
    ["🔗 Write a name for the new link (for example: youtube).", "🔗 اكتب اسم للرابط الجديد (مثلًا: youtube)."],
    ["{i} Website", "{i} الموقع"],
    ["{i} Website — {e}", "{i} الموقع — {e}"],
    ["{i} Download link", "{i} لينك التحميل"],
    ["{i} Download link — {e}", "{i} لينك التحميل — {e}"],
    ["{i} Download link ({n})", "{i} لينك التحميل ({n})"],
    ["{i} Download link ({n}) — {e}", "{i} لينك التحميل ({n}) — {e}"],
    ["checked {t}", "اتفحص {t}"],
    ["Nothing checked yet.", "لسه مفيش حاجة اتفحصت."],
    ["🔄 Check now", "🔄 افحص دلوقتي"],
    ["🔄 Checking…", "🔄 بيفحص…"],
    ["🔄 Check again", "🔄 افحص تاني"],
    ["Set the site URL first (🌐 Set site URL).", "حدد رابط الموقع الأول (🌐 رابط الموقع)."],
    ["📢 Forward any message from the channel here, or send its @username / numeric ID.", "📢 حوّل أي رسالة من القناة هنا، أو ابعت @username بتاعها أو الـ ID."],
    ["🌐 Send the site address (it must start with https://), for example https://projectzest.example.workers.dev", "🌐 ابعت عنوان الموقع (لازم يبدأ بـ https://)، مثلًا https://projectzest.example.workers.dev"],
    ["⚠️ The AI binding is missing.", "⚠️ ربط الذكاء الاصطناعي ناقص."],
    ["🧠 Working on it…", "🧠 بيشتغل على الموضوع…"],
    ["✅ Preview sent for {n} group~s (above).", "✅ اتبعتت المعاينة لـ {n} جروب (فوق)."],
    ["ℹ️ Nothing to summarize yet: fewer than 15 sampled messages, or the weekly summary switch was off.", "ℹ️ مفيش حاجة تتلخص لسه: أقل من 15 رسالة متسجلة، أو مفتاح الملخص الأسبوعي كان مقفول."],
    ["Please send text.", "ابعت نص بس."],
    ["❌ That is not a valid address. It must start with https://", "❌ العنوان ده مش صحيح. لازم يبدأ بـ https://"],
    ["❌ The address must start with https://", "❌ لازم العنوان يبدأ بـ https://"],
    ["✅ Site address saved: {u}", "✅ اتحفظ عنوان الموقع: {u}"],
    ["⚠️ Telegram refused the Mini App button: {e}", "⚠️ تيليجرام رفض زرار الميني آب: {e}"],
    ["❌ I do not know any group yet. Add the bot to your group first.", "❌ لسه معرفش أي جروب. ضيف البوت للجروب الأول."],
    ["Make the bot an admin with “Invite users via link”.", "خلّي البوت أدمن وفعّل «دعوة المستخدمين عبر رابط»."],
    ["🔗 Link for {n}:", "🔗 رابط {n}:"],
    ["/sources shows how many joined from each link.", "/sources بيعرض كام واحد دخل من كل رابط."],
    ["❌ Forward a message from the channel, or send its @username / numeric ID.", "❌ حوّل رسالة من القناة، أو ابعت @username أو الـ ID بتاعها."],
    ["❌ I cannot find that channel. Add the bot there as an admin first, then try again.", "❌ مش لاقي القناة دي. ضيف البوت هناك كأدمن الأول وجرّب تاني."],
    ["❌ The bot must be an admin of the channel (it needs it to see who joined).", "❌ لازم البوت يكون أدمن في القناة (محتاجه عشان يشوف مين انضم)."],
    ["✅ Channel saved: {t}", "✅ اتحفظت القناة: {t}"]
];
const AR_DAYS = { Sunday: 'الأحد', Monday: 'الاتنين', Tuesday: 'التلات', Wednesday: 'الأربع', Thursday: 'الخميس', Friday: 'الجمعة', Saturday: 'السبت' };
const AR_UNITS = { week: ['أسبوع', 'أسبوعين', 'أسابيع'], day: ['يوم', 'يومين', 'أيام'], hour: ['ساعة', 'ساعتين', 'ساعات'], minute: ['دقيقة', 'دقيقتين', 'دقايق'] };
const arUnit = (n, u) => { n = +n; const w = AR_UNITS[u]; return n === 1 ? w[0] : n === 2 ? w[1] : n <= 10 ? n + ' ' + w[2] : n + ' ' + w[0]; };
const AR_WHOLE = [[/^ON ✅$/, 'شغال ✅'], [/^OFF ⏸$/, 'مقفول ⏸'], [/^ON$/, 'شغال'], [/^OFF$/, 'مقفول'],
    [/^not set — see ⚙️ Site settings$/, 'مش متحددة — شوف ⚙️ إعدادات الموقع'], [/^not set$/, 'مش متحدد'],
    [/^connected$/, 'متصل'], [/^NOT connected \(add the "ai" binding and redeploy\)$/, 'مش متصل (ضيف ربط "ai" وأعد النشر)'],
    [/^🚫 Ban$/, '🚫 حظر'], [/^🔇 Mute$/, '🔇 كتم'], [/^open$/, 'مفتوحة'], [/^closed$/, 'مقفولة'],
    [/^the member may have blocked the bot\.$/, 'ممكن العضو يكون حاظر البوت.'],
    [/^Group$/, 'الجروب'], [/^a special title or a shout-out in the channel$/, 'لقب مميز أو إشادة في القناة'], [/^unknown error$/, 'خطأ غير معروف'], [/^error$/, 'خطأ'], [/^anonymous admin$/, 'أدمن مجهول'], [/^a channel$/, 'قناة'], [/^\[media message\]$/, '[رسالة ميديا]'],
    [/^Sun$/, 'الأحد'], [/^Mon$/, 'الاتنين'], [/^Tue$/, 'التلات'], [/^Wed$/, 'الأربع'], [/^Thu$/, 'الخميس'], [/^Fri$/, 'الجمعة'], [/^Sat$/, 'السبت']];
function arVal(v) {
    for (const [re, ar] of AR_WHOLE)
        if (re.test(v))
            return ar;
    return v.replace(/\buntil unmuted\b/g, 'لحد ما يتفك الكتم')
        .replace(/\b(\d+) (week|day|hour|minute)s?\b/g, (m, n, u) => arUnit(n, u))
        .replace(/🔇 Mute for /g, '🔇 كتم لمدة ')
        .replace(/\b(Sunday|Monday|Tuesday|Wednesday|Thursday|Friday|Saturday)\b/g, d => AR_DAYS[d])
        .replace(/ vs last week\b/g, ' عن الأسبوع اللي فات');
}
const AR_EXACT = new Map(), AR_PATS = [];
for (const [en, ar] of PANEL_AR) {
    if (!/\{\w+\}|~s/.test(en)) {
        AR_EXACT.set(en, ar);
        continue;
    }
    const names = [];
    let re = '';
    for (const part of en.split(/(\{\w+\}|~s)/)) {
        if (part === '~s')
            re += 's?';
        else if (/^\{\w+\}$/.test(part)) {
            names.push(part.slice(1, -1));
            re += '(.+?)';
        }
        else
            re += part.replace(/[.*+?^$()|[\]\\{}]/g, '\\$&');
    }
    AR_PATS.push([new RegExp('^' + re + '$'), names, ar]);
}
function arCore(c) {
    if (AR_EXACT.has(c))
        return AR_EXACT.get(c);
    for (const [re, names, ar] of AR_PATS) {
        const m = re.exec(c);
        if (!m)
            continue;
        return ar.replace(/\{(\w+)\}/g, (_, n) => { const i = names.indexOf(n); return i < 0 ? '' : arVal(m[i + 1]); });
    }
    return null;
}
function arLine(line) {
    const m = /^(\s*)([\s\S]*?)(\s*)$/.exec(line);
    if (!m || !m[2])
        return line;
    let r = arCore(m[2]);
    if (r == null) {
        // a switch button starts with ✅ / ⬜: translate the rest, keep the mark
        const k = /^(✅|⬜) (.+)$/.exec(m[2]);
        const r2 = k && arCore(k[2]);
        if (r2 == null)
            return line;
        r = k[1] + ' ' + r2;
    }
    return m[1] + r + m[3];
}
export const arPanel = text => String(text).split('\n').map(arLine).join('\n');
// ===== end Arabic for the control panel =====
