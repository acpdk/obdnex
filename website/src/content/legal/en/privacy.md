---
title: Privacy policy
description: How the ObdNex app and this website handle data, what stays on your phone, what anonymous sharing sends, and your rights.
updated: 2026-11-28
---

This policy covers the ObdNex app for Android and this website. In short: ObdNex has no accounts, no ads and no tracking. Your profiles, vehicle identification numbers (VINs) and history stay on your phone. Nothing about your car is sent unless you turn on anonymous sharing, which is off by default.

## Who is responsible

ObdNex is developed by Iván Martínez Muñoz (acpdk), as identified in the [legal notice](/en/legal/notice/). For any privacy question, write to [obdnex@acpdk.com](mailto:obdnex@acpdk.com).

## What stays on your phone

Vehicle profiles, VINs, scans, freeze frames, live recordings, drive test results and reports are stored only on your device. They are excluded from Android's cloud backup and are never uploaded. You decide when to export a report as PDF, CSV or JSON and who to share it with; a PDF report includes the VIN, so share it only with people you trust.

**Delete all data** in Settings erases everything the app keeps on the phone. Uninstalling the app does the same.

## Permissions and why the app asks for them

| Permission | Why |
|---|---|
| Bluetooth and Bluetooth LE | To find and connect to your OBD-II adapter. Scanning is declared as not used for location, so the app does not get your location. |
| Local network and Wi-Fi | To connect to Wi-Fi adapters. |
| USB | To connect to adapters with a cable. |
| Internet | For the daily download of shared answers and, only if you opt in, anonymous sharing. |

The app asks for permissions when you connect, not when it starts. It never asks for location, contacts, camera, microphone or files outside its own folder.

## Daily download of shared answers

Once a day the app downloads a small package with what usually fixes each trouble code, whether or not you share data. The request contains no identifier. Like any connection to the internet, it reveals your IP address to our servers and to Cloudflare, which routes the traffic. The server uses the IP address only in memory to stop abuse and never stores it or writes it to logs.

## Anonymous sharing (optional)

If you turn on **Share anonymous data**, the app sends diagnostic results so that everyone gets better answers about which repair fixes each fault.

**What is sent:**

- Make, model, year and engine size from your profile, and the fuel type the vehicle reports.
- Trouble codes with their freeze frame, readiness status, monitor test results, drive test results and sensor readings, rounded.
- The repair that fixed a code, if you choose one from the list in the app.
- Supported sensors, protocol and adapter version, and the app version.
- When you pick the make and model of a vehicle whose VIN the app did not recognise: the first 8 characters of the VIN, which describe the type of car (manufacturer and model family), not your individual car.
- The month of the report, never the exact date.

**What is never sent:** the full VIN, profile names, location, exact dates, device or advertising identifiers, accounts or contacts. Each report gets a new random identifier, so two reports cannot be linked to each other or to you.

The data is made anonymous on your phone before it leaves it and is sent encrypted (TLS). The **Shared data** screen shows each batch exactly as it is sent.

**Legal basis:** your consent (GDPR Art. 6(1)(a) and the ePrivacy rules on accessing information on your device). You can withdraw it at any time in Settings; the app works exactly the same either way. Turning sharing off also deletes anything still waiting to be sent. Reports already sent cannot be found or deleted, because nothing in them identifies you.

**Retention and publication:** reports are kept for up to 24 months and then deleted. Results are only published in aggregate, such as how often a repair fixed a code on a model, and only when at least 10 cases agree. We do not sell or share reports, and we commit not to try to re-identify anyone.

## Service providers

- **Cloudflare** routes and protects the traffic between the app, this website and our servers, as our processor. Its network may process data outside the European Economic Area under the EU–US Data Privacy Framework and Standard Contractual Clauses.
- **Our hosting provider** runs the server and its database in the European Union.
- **An AI model provider** helps us review aggregated statistics and the public catalogue of trouble codes. It never receives individual reports.

## This website

This website sets no cookies and uses no analytics, advertising, social media plugins or third-party content. Fonts, images and code are served from our own domain. Cloudflare and our hosting provider process your IP address and request details to deliver pages and protect the site (legitimate interest, GDPR Art. 6(1)(f)); we do not store them. If you email us, we use your message only to answer you and keep it until the matter is closed. See the [cookie policy](/en/legal/cookies/).

## Children

ObdNex is meant for adults who maintain a vehicle. It is not directed at children under 16, and we do not knowingly collect data from them.

## Your rights

You can ask for access, rectification, erasure, restriction, portability, or object to processing, and withdraw consent at any time, by writing to [obdnex@acpdk.com](mailto:obdnex@acpdk.com). Because the app keeps your data only on your phone and anonymous reports cannot be linked to you, in most cases we hold nothing about you; we will still answer within one month.

You can also complain to a data protection authority, such as the Spanish Agencia Española de Protección de Datos ([aepd.es](https://www.aepd.es)) or the one where you live.

## Changes

We date every version of this policy. If we change what the app sends, the app will ask for your consent again before sending anything new.
