# ArrowFlow 3D · submission worksheet

Local drafts only. Stop before hosting, uploading, inviting testers, submitting forms, sending for review or rolling out until the owner explicitly approves each external action. Confirm the Console questions against the final binary at submission.

## Account and listing

1. Confirm the public developer name, legal identity, account type and verified contacts. The [account holder](https://support.google.com/googleplay/android-developer/answer/6112435) must be 18+, accept the agreement, pay the one-time US$25 registration fee and complete applicable identity and Android device checks. For an organisation prepare [verification evidence including D-U-N-S where required](https://support.google.com/googleplay/android-developer/answer/13628312). Check Console developer verification and package registration status. Restrict team permissions and secure administrator accounts with two-step verification.
2. Create a new English (US) game. Confirm availability of dev.arrowflow before binding it permanently. Confirm pricing, countries, distribution rights and export declarations with the owner. Category Games → Puzzle. Look for Puzzle and Logic in the live tag picker and select only available accurate tags. Confirm monitored public support and privacy mailbox harshilgohil2703@gmail.com.
3. Use en-US title, short and full description text files [within 30/80/4000 characters](https://support.google.com/googleplay/android-developer/answer/9859152). Use graphics/icon.png (512 square), featureGraphic.png (1024 × 500) and phoneScreenshots in numbered order (1080 × 1920). Keep promo-1600x900.png for optional promotion. Review [preview assets](https://support.google.com/googleplay/android-developer/answer/9866151), crops and actual supported form factors before submission.
4. After approval host privacy.html at a stable public HTTPS address, readable anonymously worldwide without editing access. Check the link in a private browser. Enter the URL in App content and verify Settings → Privacy policy in the build. Review [User Data requirements](https://support.google.com/googleplay/android-developer/answer/10144311). Confirm the mailbox retention practice and policy date before going live.

## App content answers for code 2

- [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469) for closed testing and beyond. No collection or sharing of required user data types by the app. Local gameplay, preferences, transactions, records and dates never leave through the game. No account creation, no account deletion URL, no transmitted data types or security certification to claim. Manual email support outside the game is covered by the policy. Clear Android app storage to erase the save.
- [Access and ads](https://support.google.com/googleplay/android-developer/answer/9859455) → All features available without special access. No credentials, region gate, ads, in-app purchases, subscriptions or paid random items. Coins have no cash value. No advertising ID, sensitive permissions, health, financial, news or government functions. Answer any new questions from the actual build.
- Reviewer path → Open Levels, select 1, tap the upward arrow then the horizontal arrow. Normal progression unlocks levels. Rewards contains the daily puzzle and progress. Settings includes the privacy notice. No network required.
- [Target audience](https://support.google.com/googleplay/android-developer/answer/9867159) → 13–15, 16–17 and 18+. No under-13 marketing. Check local child protections in every selected market and applicable Families rules. No age verification is built in.
- [IARC](https://support.google.com/googleplay/android-developer/answer/9859655) → Game, abstract single-player puzzle. No violence, fear content, sexual content, profanity, drugs, gambling, player communication, shared location, web access or real-money transactions. Use the confirmed email and review the resulting regional certificates. Audience intent does not establish the rating.

## Testing releases

Enable [Play App Signing](https://developer.android.com/studio/publish/app-signing) with Google generating the distribution key. Keep the local upload key separate. Verify certificate fingerprints and the AAB checksum. Use the same approved artifact for both drafts and production if unchanged.

| Track | Release name | Plan |
|---|---|---|
| Internal | 1.0.0 (2) internal | Select trusted testers, up to 100. Use en-US/release-notes.txt. Inspect App Bundle Explorer, permissions, downloads, delivery, native alignment and device exclusions. |
| Closed | 1.0.0 (2) closed | Promote the tested artifact. Set countries, tester list or group and feedback email. Use the same notes. Record opt-in dates, participation, feedback and fixes. |

For each [test track](https://support.google.com/googleplay/android-developer/answer/9845334), review and release only with approval. Share the opt-in link privately after availability. Internal participants should leave internal testing before joining closed. Install from Play using the opted-in account on a clean device. Check installer, code and signing certificate against Play. Avoid uninstalling any existing save to resolve a local signing conflict.

Test fresh install, relaunch offline, complete Level 1, try a blocked move, hint, undo, restart, background/resume and daily claim twice. Check sound, vibration, text scaling, reduced motion, settings, privacy, save retention across updates and midnight UTC. Compare physical low, mid and high tier devices, API 26 and recent 16 KB devices. Record actual results in testing/feedback.csv without identifiers. Reproduce crashes, data loss, policy issues and blocked progression first. Hold for any critical or high issue, increment the code for fixes and repeat testing. Review Play pre-launch reports.

For [new personal accounts created after 13 November 2023](https://support.google.com/googleplay/android-developer/answer/14151465), keep at least 12 testers continuously opted in for 14 consecutive days before applying for production access. Provide genuine engagement, feedback and readiness evidence. Check eligibility in Dashboard and wait for access.

## Production and updates

Verify listing, countries, rights, policy status, declarations, tester evidence, support readiness and owner sign-off. Promote the approved version from the library. Review Publishing overview and outstanding warnings before sending changes for review. Monitor review outcomes and resolve findings. Check automatic publication behaviour before submission. First launch reaches the selected markets without percentage staging. For [later updates](https://support.google.com/googleplay/android-developer/answer/6346149), consider 5%, 20%, 50%, then 100% with a review between steps. Watch Android vitals crashes and ANRs, reviews, support, compatibility and save regressions daily during launch. Halt an affected staged update and ship a tested higher-code fix. Recheck target API, SDK inventory, privacy disclosures and migration tests with every release.
