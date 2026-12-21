# 08: Samba settings and Test connection

**What to build:** A Settings screen where she enters the Samba server, share, folder, username and password, and taps Test connection to see Connected or a clear error. The password is stored encrypted. No SMB encryption is required.

**Blocked by:** 01

**Status:** done

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [x] Settings are saved and shown again after restarting the app; the password is stored with EncryptedSharedPreferences and is masked on screen
- [x] Test connection reports Connected, wrong password, server not found, or share/folder not found, each as plain words
- [x] The Remove from phone after upload and Upload only on home Wi-Fi switches are shown and saved (they take effect in ticket 10)
- [x] Integration tests run the SMB client against a Samba server in a Docker container
- [x] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing

## Notes

- Test connection can also say "This username isn't allowed on that share" (the login works but the share refuses it), rather than calling that a wrong password, and "Couldn't connect: …" for anything unexpected. Settings also asks for a server or share if either is blank.
- Defaults: Remove from phone after upload is off and Upload only on home Wi-Fi is on, until she changes them. The mockup shows both on as sample state; deleting phone copies is opt-in.
- Settings are saved as she types; there is no Save button, as in the mockup.
- Checked by hand on the emulator against a Samba container (10.0.2.2): jcifs-ng on Android reports a wrong password, then Connected.
- The jcifs-ng client lives in its own JVM module, `smb`, so its integration tests run against Samba in Docker without Robolectric.
- The Upload only on home Wi-Fi subtext reads "Waits for Wi-Fi, never uses mobile data", following docs/spec.md rather than the mockup's "Queues the listing until the server is reachable".
- Server names are looked up in DNS, then by NetBIOS broadcast, so a NAS known only by its NetBIOS name is found. No automated test covers the broadcast lookup: Docker doesn't provide one.
- Not checked on Android by an automated test: Connected, wrong password, and share/folder not found (only by hand, above). Opening Settings for the first time builds EncryptedSharedPreferences on the main thread; it is quick on the emulator.
