# Play Console setup

## Data safety form

| Question | Answer | Why |
| --- | --- | --- |
| Does the app collect or share required user data types? | **No** | The developer receives nothing, and there are no analytics, ads or crash SDKs. |
| Location | Not collected | WiFi results are only used on the device. |
| Photos | Not collected | Floor plans stay in private storage. |
| Purchase history | Not collected | Play Billing reports the status to the device only. |

**Check before you submit:** the tests a user starts reveal their IP address to Cloudflare and Team
Cymru, like any web request. Google asks you to declare IP addresses according to how they are used.
Netora does not use them to identify or locate anyone, which is why the answer is "No", but the
declaration is yours: compare it with
[Google's guidance](https://support.google.com/googleplay/android-developer/answer/10787469).
Repeat this check whenever a library or server is added.

## Permissions

| Permission | Used for |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Tests and connection status |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` | Reading WiFi details, asking for a scan |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Android requires them to list WiFi networks. Foreground only; asked for in the tools that need it, with an explanation |
| `CAMERA` | Scanning WiFi QR codes; asked for when scanning starts |
| `com.android.vending.BILLING` | Google Play purchases |

No background location, storage, phone, accessibility or advertising ID access, so no special
declaration form applies.

## App content

- Privacy policy: publish `PRIVACY_POLICY.md` at a public web address and enter the link.
- App access: everything is reachable without an account.
- Ads: none. Target audience: 18 and over is simplest, and avoids the families rules.
- Content rating questionnaire: utility app, no user content.
- Financial, health, government, news features: none.

## Premium products

Create five **one-time products** with exactly these IDs, and activate them. All of them unlock the
same features. The app shows the price Google Play returns and hides products that are not active.

| Product ID | Name in the app | Planned price |
| --- | --- | --- |
| `premium_basic` | Small | 9.000 ₫ |
| `premium_standard` | Medium (suggested) | 29.000 ₫ |
| `premium_plus` | Large | 49.000 ₫ |
| `premium_pro` | Extra large | 99.000 ₫ |
| `premium_lifetime` | Max | 199.000 ₫ |

## Purchase tests

Needs a payments profile, active products, the app on the internal testing track, and your account
under **Settings > License testing**. Install from the testing link, then check:

1. Prices appear in your currency.
2. "Test card, always approves" unlocks Premium at once.
3. "Test card, always declines" shows an error and unlocks nothing.
4. "Slow test card, approves after a few minutes" shows that payment is processing, then unlocks.
5. "Slow test card, declines after a few minutes" never unlocks.
6. Closing Google's sheet shows no error.
7. After clearing the app's data, **Restore purchases** brings Premium back.
8. After refunding and revoking the order, Premium ends the next time the app is opened online.
9. In airplane mode, a bought Premium keeps working and the price list offers **Try again**.
