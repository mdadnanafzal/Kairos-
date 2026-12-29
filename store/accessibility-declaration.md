# Google Play: Accessibility permission

Draft answers for the Play Console. Check the exact questions there, and keep these texts true:
if `LimitWatcherService` ever does more, change them here, in `strings.xml` and in `WatcherGuideSheet`.

## Is Kairos an accessibility tool?
No. It isn't made mainly for people with disabilities.

## Why does Kairos use the AccessibilityService API?
Kairos helps people reduce their screen time. The user sets a daily limit for an app. The
service tells Kairos which app is open, so it can show a full-screen "Time's up" page the moment
the limit is reached. This is a core feature, and it only runs after the user turns it on.

With the same information, Kairos also:
- warns when an app's limit or the user's own daily limit is close or reached
- suggests a break after a long stretch of social apps, and says when the user's social media limit is reached
- keeps the Kairos home screen widget up to date

## What data does it use?
Only the package name of the app on screen. It listens to one event type (`typeWindowStateChanged`),
and `canRetrieveWindowContent` is `false`, so it can't read the screen or what the user types.
Nothing is collected or shared: all data stays on the phone.

## How does the user agree?
Before opening Android's settings, Kairos shows its own page that explains what is used and why,
with "Agree and open settings" and "Not now". Kairos works without it (only blocking and on-time
warnings are missing). Settings and the phone app are never blocked, so it can always be turned off.

## Video for the review
Google may ask for a short video. Show: the explanation page, turning the permission on, setting a
limit, and the "Time's up" page.
