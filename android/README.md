# KompaktOS-Maps

#### Local configuration:

To build debug and release versions of the app, add the following entries to `local.properties`:
```properties
mudita_repo_username={your.nexus.username}
mudita_repo_password={your.nexus.password}
mudita_nexus_repo_url={your.nexus.url}
```

For the release build, additional Sentry configuration is required:
```properties
sentry_url={sentry.url}
sentry_project={sentry.project}
sentry_org={sentry.org}
sentry_auth_token={sentry.auth.token}
```

In the code, apart from texts from the Frontitude, there are also hardcoded texts in [values/phrases](app/res/values/phrases.xml) used for navigation POI (Points of Interest) type names.