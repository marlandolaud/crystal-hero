# 08: Samba settings and Test connection

**What to build:** A Settings screen where she enters the Samba server, share, folder, username and password, and taps Test connection to see Connected or a clear error. The password is stored encrypted. No SMB encryption is required.

**Blocked by:** 01

**Status:** ready-for-agent

Spec: `docs/spec.md` · Mockups: `docs/mockups/`

- [ ] Settings are saved and shown again after restarting the app; the password is stored with EncryptedSharedPreferences and is masked on screen
- [ ] Test connection reports Connected, wrong password, server not found, or share/folder not found, each as plain words
- [ ] The Remove from phone after upload and Upload only on home Wi-Fi switches are shown and saved (they take effect in ticket 10)
- [ ] Integration tests run the SMB client against a Samba server in a Docker container
- [ ] Unit, integration and UI tests cover the new behaviour; the full suite passes, coverage stays at 90% or above, and mutation testing reports no surviving mutants worth killing
