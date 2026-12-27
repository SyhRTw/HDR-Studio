# Security policy

## Supported versions

Only the latest `1.x` release receives fixes. HDR Studio is a local, offline
image utility; it does not run a server or receive network input.

## Reporting a vulnerability

Please **do not** open a public issue for security problems. Use GitHub's
private vulnerability reporting for this repository (Security → Report a
vulnerability), or contact the maintainer listed on the repository profile.

Useful details:

* Android version and device model
* HDR Studio version
* A description of the problem and reproduction steps
* A crash log if available

## Privacy reminder

The app reads photos you explicitly pick and can preserve GPS, camera and
capture-time metadata in exported files. Before posting a bug report, remove or
redact location data and any personal photos. Never attach an unredacted
diagnostic report or photo containing private metadata to a public issue.

## What we consider in scope

* Crashes, memory corruption or data loss caused by HDR Studio
* Path traversal or unintended access to files outside the photo picker and
  the app's private working directory
* Inadvertent network access (the app intentionally requests no INTERNET
  permission)

Out of scope: behavior of the system photo picker, gallery apps, the device's
HDR implementation or third-party apps that strip HDR metadata.
