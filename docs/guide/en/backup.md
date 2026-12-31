# Backup

**Settings → Perihel → Backup**

![Backup settings](../assets/screens/backup.png){ width="220" }

A backup is a file with your whole layout and settings: desktops, dock, tabs, folders, widgets, every screen position and your choices. It does not hold API keys, sign-ins to services, the recent searches, or the apps in your private space.

## By hand

- **Make a backup:** Android's file picker asks where to save it, on the phone or in a cloud app such as Google Drive, OneDrive or Nextcloud, when that app is installed.
- **Restore a backup:** pick a backup file. It replaces everything, after you confirm.

## Automatically

- Choose **daily** or **weekly** (off by default). Android runs it at night, and only when something changed.
- **Destination:** a folder (a new file with the date each time, keeping the last 1 to 10, 5 by default) or one file that is overwritten. Some cloud apps only offer the second.
- The settings show when the last backup ran, or what went wrong. A notification only comes when a backup fails.
- **Restore** lists the backups in your folder, newest first, or lets you pick any file.

!!! tip
    Before you reinstall Perihel, make a backup: a reinstall starts from scratch.
