# ArrowFlow 3D rewarded ads

AdMob registered as an unlisted Android game. The application ID is dev.arrowflow. The Google Play listing has not been linked.

| Placement | Reward | Location |
| --- | --- | --- |
| ArrowFlow - Revive | One heart | Classic defeat dialog |
| ArrowFlow - Hint | One inventory hint | Shop and empty Classic hint supply |

Both placements are optional. A free restart remains available. No forced ads, banners or automatic interstitials are included. Each placement offers up to five completed videos per UTC day. The local limit is a gameplay rule, not server-side fraud protection.

## Build safety

Debug, QA, preview and ordinary unsigned release builds use the Google sample application and rewarded unit IDs. The actual AdMob app and unit identifiers are public resource identifiers in app/build.gradle.kts and used only for a signed production release. Never put signing keys or account credentials into source control. Do not use a production build for ad testing.

## Flow

RewardVideos.kt requests UMP consent information at the first ad request of the activity, presents required consent forms and checks canRequestAds before loading and showing. The UMP privacy choices button appears in Settings when required after this check. Ad loading is on demand, with a 20-second load timeout. The reward is credited only by the Google earned-reward callback. Closing without earning grants nothing. A unique ticket and the serialized wallet ledger prevent duplicate credits. The revive is first saved as an inventory item, then redeemed when the failed board resumes. If the screen is recreated after earning, use the saved revive manually.

## QA

Run .\gradlew.bat -Pcoverage :app:qaHost :app:assembleDebug and .\gradlew.bat -Pqa :app:qaDevice. The connected suite uses dev.arrowflow.qa. For a manual playback check use sample IDs, open Shop, complete a video and confirm one extra hint. Lose all hearts on a Classic board, complete the revive video, dismiss it and verify one heart with the same remaining arrows. Repeat offline and check free retry. Check early closure, consent choices, no fill and app interruptions on physical devices before launch.

## Before live serving

- Configure applicable consent messages in AdMob Privacy & messaging, review age and regional treatment, and test the required and optional consent flows.
- Check Google Play ads, advertising ID and Data Safety declarations against the final merged manifest, SDK configuration and privacy policy. Host the updated policy.
- Link the published store listing in AdMob when available, set the developer website, verify app-ads.txt and check readiness status and account requirements.
- Local test delivery does not establish live fill, review approval or revenue.

[Rewarded ads](https://developers.google.com/admob/android/rewarded) · [Consent](https://developers.google.com/admob/android/privacy) · [SDK data disclosures](https://developers.google.com/admob/android/privacy/play-data-disclosure)