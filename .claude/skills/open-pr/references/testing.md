# `/open-pr --test`: manual test (open-pr §8)

After the PRs are open (§7), test every criterion agreed in §2 by hand on an emulator against a
DHIS2 server, and record the outcome in the ticket. The PRs are not edited, except by a fix
(step 4).

The Jira rules in `references/criteria.md` apply. In addition:

- **Never write, print or ask for credentials in the conversation.** They live in the
  developer's `local.properties` and never go into the ticket, the PR or a tracked file.
- **Without agreed criteria** (§2 was skipped: no ticket or no Atlassian connector), say so and
  stop: there is nothing agreed to test and no ticket to record the outcome in.
- In a stack, test the **top** branch, which holds the whole change.
- **Nothing to test by hand** (refactor, build tooling, a pure test change): say so, and if the
  developer agrees, record "Manual test: not applicable — <reason>" as the ticket's Test outcome
  (step 5) and stop there.

## 1. Server

1. **Credentials**: `DHIS2_USER` and `DHIS2_PASSWORD`, from the environment or else from
   `local.properties` (from a git worktree, the main checkout's). Check them first with
   `bash <skill-dir>/scripts/dhis2_server.sh creds`. Exit 4 means they are missing: ask the
   developer to add both lines themselves, and wait. Never guess a password, not even a common
   demo one. If they fail on the chosen server, say so and ask the developer to update them.
2. **Server**: the one in the ticket's environment field or description, unless the developer
   chooses another (for example, when the ticket's server is down). Check it with
   `bash <skill-dir>/scripts/dhis2_server.sh check <url>`, and say so if its version differs from
   the one the ticket reports: it can change the result.
3. **No server, or it cannot be reached**: ask the developer to create an instance in the
   Instance Manager (https://im.dhis2.org), with a DHIS2 version the ticket applies to and an
   empty or demo database as they choose, give you its URL, and put its credentials in
   `local.properties` themselves. Run `creds` again and check it the same way.
4. **Metadata**: decide from the criteria whether the server already has what the test needs. If
   not, show a plan and wait for a yes: the objects, their names (all prefixed with the ticket key,
   `ANDROAPP-1234 <name>`), counts, and the server settings the criteria depend on. Generate the
   payload with a script in the session's temporary directory, never in the repository:

   ```bash
   bash <skill-dir>/scripts/dhis2_server.sh import <url> <payload.json>
   bash <skill-dir>/scripts/dhis2_server.sh api <url> 'me?fields=id,username'
   bash <skill-dir>/scripts/dhis2_server.sh assign-ou <url> <user-id> <ou-uid> [--search]
   ```

   Use `--search` only when the test involves tracker search. Check the result with `api` before
   using the app. On any server, import or change nothing (`assign-ou` included) without that
   yes, and never change or delete another ticket's objects.

## 2. Device and app

```bash
bash <skill-dir>/scripts/emulator.sh start         # the attached device; exit 3 lists the AVDs
bash <skill-dir>/scripts/emulator.sh start <avd>   # boots it and waits until it is ready
bash <skill-dir>/scripts/emulator.sh install       # builds and installs com.dhis2.debug
```

`start <avd>` can take minutes and `install` runs a Gradle build: give them a 10-minute timeout
or run them in the background, since a call that times out also kills the emulator it started.
`start` prints the serial; with more than one device attached, prefix every command, `adb`
included, with `ANDROID_SERIAL=<serial>` (each shell call starts fresh). Before `install`, check
that the checkout is on the branch to test; `install` prints the branch and commit it built.

When nothing is attached, ask which AVD to start; a device the developer already runs is
preferred. `install` keeps the app's data, so the app may open logged in to another server or
user: ask before `adb shell pm clear com.dhis2.debug`, which deletes local data, including
anything not synced. Log in through the app's UI. The login is part of the test: a failure there
is a result, not something to work around.

## 3. Run each criterion

For each criterion, in order:

1. Write its script, numbered steps and the expected result, from the agreed criterion only.
2. Drive the app:

   ```bash
   bash <skill-dir>/scripts/emulator.sh ui <tmp>/ui.xml           # elements and tap centers
   bash <skill-dir>/scripts/emulator.sh shot <tmp>/ac1-step2.png
   bash <skill-dir>/scripts/emulator.sh type-prop DHIS2_PASSWORD  # types it without showing it
   ```

   Each `ui` line is `(x,y)  flags  label  resource-id`; a clickable row without a label of its
   own shows its children's in brackets. Find elements by label or resource id. The dump also
   lists views drawn behind others (a collapsed panel, say): confirm on the screenshot that the
   element is visible. Act with
   `adb shell input tap <x> <y>`, `input text` (spaces as `%s`) and `input swipe` (300 ms or
   more). Content loads asynchronously: if an element is missing, wait and dump again before
   concluding anything. **Look at every screenshot before acting on it.** The `android` CLI
   (`android layout`, `android screen capture --annotate`) may be used when installed.
3. Follow the steps **exactly as agreed**. Do not take a shortcut because you know what the code
   is meant to do, and never change a step to make it pass.
4. Record the result:
   - **Pass**: the expected result was seen; keep the screenshot that shows it.
   - **Fail**: expected vs observed, the screenshot, and on a crash or freeze an excerpt of
     `adb logcat -d` for `com.dhis2.debug` from around that moment.
   - **Blocked**: the server, data or device prevented the test; say exactly what.
5. When what you see neither clearly matches nor contradicts the expected result, stop and ask
   the developer. Do not decide on their behalf.

## 4. A criterion fails

Show it with its evidence and ask whether to fix it now or record it as failed. A fix follows
open-pr §5, on the branch that owns the code: lint and the affected tests, one commit
(`fix: [KEY] address manual test findings`), a review of that commit, `gh stack rebase` and a size
check in a stack, a push, and that review round added to the PR's `Code review` section. Then test
the failed criterion again, plus any other the fix could affect.

## 5. Record the outcome

1. **Screenshots**: pick the ones that prove each result (one or two per criterion), show the
   list, and after a yes attach each one with `uploadAttachmentToJiraIssue`. Call it with
   `filePath` (absolute): it returns `collection` and an `uploadCommand`, a curl that works once
   within 2 minutes. Run it and keep `data.id` from its output. Call the operation again with
   `fileId` set to that id to attach the file.
2. **Description**: read it with `responseContentFormat: html` and write it with
   `contentFormat: html`; markdown cannot carry images. Keep everything before
   `<h2>Test outcome</h2>` exactly as read, and replace that section or append it, so it stays
   **last**. Show it and wait for a yes before calling `editJiraIssue`:

   ```html
   <h2>Test outcome</h2>
   <p>Tested <yyyy-mm-dd> by <developer> with Claude (<code>/open-pr --test</code>) at <short sha>, PR <number(s)>.<br>
   Server: <url> (DHIS2 <version>) · Device: <AVD or model>, Android <version> · Metadata: <KEY>-prefixed objects | existing configuration</p>
   <table><thead><tr><th><p>AC</p></th><th><p>Result</p></th><th><p>Notes</p></th><th><p>Screenshot</p></th></tr></thead><tbody>
   <tr><td><p>AC1 <short name></p></td><td><p>Pass</p></td><td><p>What was seen.</p></td>
     <td><figure data-type="media-single" data-layout="align-start" data-width="200" data-width-type="pixel"><div data-type="media" data-media-type="file" data-id="<data.id>" data-collection="<collection>" data-alt="<file name>"></div></figure></td></tr>
   </tbody></table>
   <p>Notes: <anything that affects how to read the results></p>
   ```

   For a bug, name the rows after the ticket's steps ("Step 3: …"). One `<figure>` per
   screenshot; several in one cell stack. A row without one gets `<p>–</p>`. Never pass
   `inlineFileId` for these files: it attaches them a second time. Check the description
   `editJiraIssue` returns; an empty `data-collection` there is expected: Jira keeps only the id.
3. Report the result per criterion and what was created on the server (names and uids).
4. Clean up: `emulator.sh stop` shuts down only an emulator the script started. Keep the
   metadata, since others may reuse it, and the screenshots in the temporary directory.
