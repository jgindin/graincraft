# Google Play declarations

Answers for Play Console, under Policy and programs > App content, with the reason for each. They
describe what the app does today. A change to what the app stores or sends has to change these
answers and `site/privacy.html` with it. Play Console words its questions a little differently over
time, so go by the meaning.

| Section | Answer | Why |
|---|---|---|
| Privacy policy | https://graincraft-studio.com/privacy.html | The app links to it too, in Settings under About. |
| Ads | No, the app does not contain ads | It has no ad code. |
| Sign-in details: is any part of your app restricted? | Yes | Google Drive sync needs a Google sign-in. It is optional, but Google asks about any part of the app and makes no exception for that. What to enter is under [Sign-in details](#sign-in-details). |
| Target audience | 13 to 15, 16 to 17, and 18 and over | Teenagers do woodworking too, and nothing in the app is unsuitable for them. Google's rules for children's apps start with the groups under 13 in most countries. Leave the box that restricts minors unticked. |
| Advertising ID | No | The app does not ask for the permission. |
| Government app | No | |
| Financial features | None | Lumber prices are notes the user types. |
| Health | None | |
| News app | No | |

## Sign-in details

- **Name:** Google Drive sync (optional)
- **Username and password:** those of a Google account made only for the review, with nothing personal
  in it and 2-Step Verification off. They must keep working, from anywhere. They are typed into Play
  Console and never kept in this repository.
- **Any other instructions:**

```text
Signing in is optional. Everything except Google Drive sync works without an account.

To test Google Drive sync: open Settings, choose Google Drive under Storage, and sign in with the Google account provided. The app only uses files it creates in that account's Google Drive.

Boards are designed in our free desktop app, so Designs is empty until a design file is imported or synced. Lumber, Shop and Woods can be used right away.
```

## Data safety

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | No |
| Which ways to create an account does your app support? | It does not let users create an account |

**Why "No":** Google counts data as collected when an app sends it off the device to the developer or
to someone the developer chose.

- The app has no server, ads, analytics or crash reporting, and its only permission is `INTERNET`.
- Google Drive is off until the user connects it. The files then go straight to the user's own
  Drive, where we cannot read them.
- The address of the connected Google account is read to show it in Settings, and stays on the
  device.

## Content rating

Choose the category for all other app types (not a game, and not a social or communication app).
Answer No to everything: violence, fear, sexual content, language, drugs, gambling, users talking to
each other or sharing content, sharing location, and buying digital goods. The rating should come
out as suitable for everyone. That does not conflict with the target audience of 13 and over: one
rates the content, the other says who the app is for.
