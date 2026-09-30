# Play Store listing

Source of truth for listing text: `fastlane/metadata/android/<locale>/`. Validate with `python3 scripts/check-store-metadata.py` (also run in CI).

## Title (≤ 30) — 20 chars
`TapGo - Auto Clicker`

## Short description (≤ 80) — 80 chars
`Auto tap and swipe with visual workflows. Private, offline, you stay in control.`

## Full description (≤ 4000)
```
TapGo is an auto clicker and gesture workflow builder for Android. Set up the taps, swipes and holds you want, choose the timing, and press Play. TapGo repeats exactly what you configured — nothing more.

QUICK AUTO CLICK
• Show floating controls over any screen and drag numbered targets where you want to tap
• Add more tap targets or a swipe with start and end handles
• Pick an interval from 50 ms to minutes, and repeat until you stop or for a fixed number of rounds
• Tap a target to switch it off without deleting it
• Save a Quick session as a reusable workflow

VISUAL WORKFLOW BUILDER
• Build a timeline from tap, swipe, hold and wait steps
• Reorder, duplicate, enable or disable any step
• Place steps directly on the screen or fine-tune positions and timing with sliders
• Preview the sequence and see how long each round takes before you run it
• Repeat the whole workflow, with an optional pause between rounds

ALWAYS IN CONTROL
• Automation only starts when you press Play
• A red Stop button is always on screen; pause and resume at any time
• Safety limits: a minimum gap between gestures, a maximum run time, and an automatic stop when the screen turns off

PRIVATE BY DESIGN
• No account and no sign-in
• Workflows are stored only on your device and are not uploaded to any cloud
• TapGo does not read what is on your screen

TAPGO PRO (one-time purchase)
• Unlimited saved workflows (the free version keeps 3)
• Section loops: repeat part of a workflow several times
• Double tap steps
• Import and export workflow files
• No ads

You can also remove ads only, with a separate one-time purchase.

ACCESSIBILITY SERVICE
TapGo uses Android's Accessibility Service API to perform the gestures you set up and to show its floating controls. This permission is needed because Android only allows apps to perform taps and swipes through this API. TapGo does not read screen content, does not collect or share personal data through this permission, and never presses anything on its own. You can switch the service off at any time in Android settings.

Please use automation responsibly and follow the terms of the apps and games you use. TapGo is not affiliated with any other app or game.
```

## Keyword map (truthful features → natural phrases)
| Feature in build | Phrases used naturally |
|---|---|
| Quick Auto Click floating controls | auto clicker, auto tap, tap automation |
| Swipe targets / swipe steps | auto swipe, swipe automation |
| Workflow timeline | gesture automation, workflow builder, tap sequence |
| Repeat / interval | repeat taps, tap interval, click interval |
| Hold step | long press, hold |
| On-device storage | offline, private, no account |
See `ASO_KEYWORDS.md` for density guidance. No competitor names, no "best/#1/top", no prices in metadata.

## Localization plan
| Phase | Locale | Notes |
|---|---|---|
| Launch | en-US | Default listing |
| Launch | en-IN | Same text initially; adjust spelling/idioms after first reviews |
| +1 month | hi-IN | Translate listing + in-app strings (move remaining UI copy to `strings.xml` first) |
| Later | es-419, pt-BR, id-ID, vi-VN, tr-TR | Prioritise by Play Console acquisition reports |

## Release notes template (≤ 500 chars per locale)
```
What's new in <version>:
• <user-visible improvement>
• <fix>
Thanks for your feedback — contact support from Settings → About.
```

## Support copy
- Support email: set in Play Console → Store settings (must match `AppLinks.SUPPORT_EMAIL`).
- Website: https://king-of-flame.github.io/TapGo-Auto-Clicker/
- Privacy policy: https://king-of-flame.github.io/TapGo-Auto-Clicker/privacy.html

## Accessibility Service explanation for users (listing / FAQ)
TapGo uses Android's Accessibility Service API to perform the taps, swipes and holds you set up, and to show its floating controls. Android only lets apps perform gestures through this API. TapGo does not read screen content, does not collect or share personal data through it, and never presses anything on its own. You can switch it off any time in Settings → Accessibility.

## Category & tags
Category: **Tools**. Tags (Console): Automation, Productivity tools (choose from Console's list; only truthful ones).

## Contact details / other listing fields
Email (required), website (optional), phone (optional). App category: Tools. Contains ads: Yes. In-app purchases: Yes.
