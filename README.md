# Cool Gits

An open-source Android app that works like a file manager for your GitHub repositories.

## Download
1. Open this repo's **[Download](https://github.com/nkashverma18/Cool-git/actions/runs/51257605361/artifacts/17630363829)** page and download the latest APK.
2. Open it on your phone and allow "Install unknown apps" when asked. Needs Android 8 or newer.

To build it yourself, fork the repo and run the **apk** workflow in the Actions tab.

## How to use
1. Create a [fine-grained token](https://github.com/settings/personal-access-tokens). Pick only the repos you need, with **Contents: Read and write**. Add **Actions: Read** for APK downloads.
2. Sign in, then open a repo.
3. Upload, create, edit, move, delete, zip or extract. Changes are staged first.
4. **Hold to save changes** to make one commit.
5. **Get latest APK** saves the APK from that repo's newest Actions build.

AI edit is optional. Add your own Google, NVIDIA, Groq or OpenRouter key with the key icon.

## Limits
- GitHub rejects files over 100 MB, and rate limits can stop very large extracts.
- A very large file can also run the phone out of memory.
- Uploads and new zips are limited to 20 MB.
- Codespace files that are not pushed are not visible.

## Terms of use
- Use it only with accounts and repositories you are allowed to change.
- Follow [GitHub's Terms](https://docs.github.com/en/site-policy/github-terms/github-terms-of-service) and [Acceptable Use Policies](https://docs.github.com/en/site-policy/acceptable-use-policies/github-acceptable-use-policies). Do not use it for spam, automation abuse, malware or other people's content.
- Follow your AI provider's terms. Check AI edits before saving.
- The software is provided "as is", without warranty. Keep backups. You are responsible for your commits and your account.
- This project is not affiliated with GitHub or any AI provider.

## Privacy
- The project runs no server and collects no analytics.
- Your token and AI key are stored encrypted on your phone.
- Requests go to GitHub (including its file and avatar hosts) using your token.
- With AI edit, the open file, your instruction and your key go to the provider you chose, under its privacy policy.
- Signing out removes the GitHub token. Uninstalling the app removes all stored data. You can revoke tokens and keys at any time.

## License
Code: MIT (see LICENSE). The Great Vibes font is under the SIL Open Font License.
