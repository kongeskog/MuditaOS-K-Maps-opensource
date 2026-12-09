# Map Update Mechanism

## How it works

The app compares the `timestamp` field from the API response against the local file's last-modified time to determine whether a newer version of a map is available:

```
updateAvailable = apiTimestamp > file.lastModified()
```

- `apiTimestamp` — parsed from `regions_metadata.json`, treated as UTC
- `file.lastModified()` — OS modification time of the `.obf` file, set when the download completes

A user can only download a file after it is served by the backend, so `file.lastModified()` is always ≥ the moment the file became available. A new map publication is detected correctly as long as the new `timestamp` is strictly greater than the previous `timestamp`.

> **Clock skew caveat:** `file.lastModified()` is set by the device OS clock at download time. If the device clock is set significantly in the past, `file.lastModified()` may be earlier than the API `timestamp` even for a current map — causing a permanent false "update available" state. This is an inherent limitation of comparing a server-side timestamp against a client-side file time.

## Timestamp field rules

### Format

```json
"timestamp": "2026-04-15T12:00:00"
```

- ISO 8601 datetime, interpreted as UTC by the app
- Seconds precision is sufficient

### Value

| Rule                                                                   | Reason |
|------------------------------------------------------------------------|---|
| Set to the exact moment the files are fully available behind the CDN   | If set earlier (files not yet served), users will see a permanent "update available" loop until wall-clock time catches up |
| Must be strictly greater than the previous map publication's timestamp | The comparison is `>`, so equal timestamps are treated as up-to-date |
| Must not be set to a past date (e.g. OBF creation date)                | `pastDate > recentDownloadTime` is always false — updates are never detected |


### Deployment sequence

```
1. Upload all new .obf.zip files to the CDN origin
2. Verify all files are accessible (no 404s)
3. Update regions_metadata.json with the new timestamp = NOW (UTC)
4. Invalidate the CDN cache for regions_metadata.json only
```

Updating `regions_metadata.json` last ensures the timestamp is never ahead of file availability.

