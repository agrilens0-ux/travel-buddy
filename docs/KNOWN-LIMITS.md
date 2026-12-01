# Known limits (for the owner)

Plain notes on things the app does not do, or does only approximately. None of them loses data.

- **Speech models.** The offline speech models (Vosk) are downloaded over HTTPS only. There is no checksum to compare the file with, so a damaged download is only noticed when the model fails to load.
- **Reminders can be a few minutes late.** Plan reminders, leave alerts, document alerts and Before-you-leave tasks use the phone's background job system (WorkManager), not exact alarms. Battery saving can delay them by a few minutes. This is on purpose: exact alarms need an extra permission and use more battery.
- **Reminders on the lock screen.** All notifications hide their details on a locked screen. They show only "Travel Buddy" and a general line such as "A reminder". Phones that already had the app get new notification channels automatically, so the change also applies to them.
- **PIN guessing delay.** After 5 wrong PINs the app waits 30 seconds, then 1 minute, 5 minutes, 15 minutes and 30 minutes for each further wrong try. The wait is saved, so closing the app does not skip it, and a changed phone clock does not shorten it. The "erase after N wrong tries" option still works on its own and may erase before or during a wait. Someone who can erase the app's data or the whole phone is not slowed, but then the encrypted data is gone as well.
- **Group sync uses one shared key.** Everyone in a group holds the same secret key, so any member can write changes that look like they came from someone else. Use groups only with people you trust.
- **Settle-up is a short list, not always the shortest.** The "who pays whom" list is made by letting the biggest debtor pay the biggest creditor, again and again. It always settles everything and is usually very short, but it is not proven to be the smallest possible number of payments. The screens say "a short list of payments" for this reason. The sentence lives in `SettleText` (logic/SettleText.kt) and iPhone must use the same words.
- **Amounts have two decimals.** Only currencies with two decimal places can be typed (for example USD, EUR, INR). Currencies with none or three decimals (JPY, KWD) are handled as two-decimal amounts.
- **Wi-Fi sync is limited on purpose.** It serves at most 4 phones at once, each frame is at most 8 MB, and a stranger who connects gets no answer.
- **Full phone.** If the phone has no free space, saving a note, conversation, plan or document photo shows "Not enough space on this phone to save" and keeps what was already saved.
