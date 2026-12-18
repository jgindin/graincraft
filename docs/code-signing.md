# Code signing (Windows)

The Windows MSIs are signed through [SignPath](https://about.signpath.io)'s free program for
open-source projects. The certificate belongs to SignPath Foundation, so Windows shows "SignPath
Foundation" as the publisher. SmartScreen can still warn about a new release until the certificate
has built up reputation, but it names a verified publisher instead of "Unknown publisher".

`release.yml`'s `sign-windows` job sends each MSI to SignPath when a release is published, waits
for someone to approve the request on SignPath, and publishes the signed MSIs. Until the repository
has the `SIGNPATH_ORGANIZATION_ID` variable, that job is skipped and releases carry unsigned MSIs.
If signing fails or nobody approves within five hours, nothing is published; re-run the failed
jobs once the request can be approved.

## Setting it up

1. Apply at [signpath.org/apply](https://signpath.org/apply) with this repository. The
   [terms](https://signpath.org/terms) require multi-factor authentication on GitHub and SignPath,
   and the README's "Code signing policy" section.
2. Once accepted, in SignPath:
   - add the predefined **GitHub.com** trusted build system and link it to the project;
   - install the [SignPath GitHub App](https://github.com/apps/signpath) on this repository;
   - name the project slug `graincraft` and the signing policy slug `release-signing`, and make
     the policy require manual approval;
   - create an artifact configuration with the slug `msi` from
     [`.signpath/artifact-configuration.xml`](../.signpath/artifact-configuration.xml);
   - create an API token for a user who may submit to that policy.
3. In the GitHub repository settings (Secrets and variables → Actions):
   - the secret `SIGNPATH_API_TOKEN`: the API token;
   - the variable `SIGNPATH_ORGANIZATION_ID`: the organization id from SignPath.

The next version bump then waits for approval on SignPath before it publishes.
