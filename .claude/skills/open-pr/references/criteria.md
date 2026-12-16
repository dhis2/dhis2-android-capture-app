# Agree the criteria (open-pr §2)

Before the diff is measured or reviewed, agree with the developer what the change must do, and
make the ticket say it. The reviewer (§5) checks the diff against it, and `--test` (§8) tests it.

**Requires the PR's ticket key and an Atlassian connector** (Jira tools such as `getJiraIssue`
and `editJiraIssue`). Without either, say so, skip this section, and let the reviewer take the
purpose from the commit messages. Operations that are not primary tools are found with the
connector's `discover` and run with its execute tool for their risk tier.

Rules for every Jira step of open-pr (§2 and §8):

- **Every Jira write is shown to the developer first and needs an explicit yes**: the criteria,
  the test outcome and each attachment. Once approved, write it; add no comment about it.
- **Never change the ticket's status.** People move it through the workflow.
- Talk to the developer in their language; write Jira text in English.
- **Never make assumptions.** When the ticket, the screen or a result is unclear, ask.

## What is agreed, by issue type

- **Feature** (Story, Feature): the **acceptance criteria**, validated and completed where they
  have gaps. You may propose missing criteria or regression checks, each labelled as a proposal
  for the developer to accept or reject.
- **Bug**: **the expected result. No new criteria.** The ticket's steps to reproduce and expected
  result are the test. Clarify only what is unclear in those steps and that expected result, and
  propose nothing beyond the bug as reported: no extra scenarios, edge cases, regression checks or
  general cases. The aim is to be accurate about what the ticket reports.
- **Task**: an informal type, often without criteria. Restate in a few sentences of your own what
  the ticket asks, and ask only what you need to understand it. Do not widen or invent the scope.
- **Any other type** (Improvement, Sub-task, Spike…): ask the developer which of the three to follow.

## Steps

1. **Read the ticket**: `getJiraIssue` with `view: evidence`, its comments
   (`listJiraIssueComments`) and linked issues. Comments often hold the real reproduction
   conditions or a later decision that changes the expected result. When
   `appliedContentFormat` is `html`, write the description back in HTML, or content is lost.
2. **Extract what it says**, in the ticket's own wording, without merging, rewording or
   completing anything:
   - **Feature**: the acceptance criteria;
   - **Bug**: steps, actual result, expected result, and the server, version, org unit, program
     and user it names. Map each step to the expected result given for it. Behaviour the steps
     never reach (a general rule table, say) is listed as "not exercised by the steps", not
     tested;
   - **Task**: what is to be done and why, and what "done" looks like, if it says.
3. **Find the gaps.** For each criterion or part of the ask, check that its outcome can be
   observed (a value, a message, a locked field, a saved event, a command's behaviour), that its
   preconditions are stated (server, metadata, user, org unit, program rules, sync state, device
   settings), and, for a feature or a task, what happens in the edge cases it leaves open (empty
   value, offline, a second edit…). Write each gap as a question. **Do not answer it yourself, and do not add a criterion**
   beyond the proposals a feature allows.
4. **Agree.** Show the extracted criteria (or your restatement of the task) and the numbered
   questions. Repeat until the developer confirms one final list:

   ```markdown
   **AC1 — <short name>**
   - Preconditions: …
   - Steps: 1. … 2. …
   - Expected: …
   ```

   For a task whose outcome is not tested step by step, a short numbered list of what it must
   achieve is enough.
5. **Write to the ticket only what was clarified or added**, in the format it was read in, and
   leave the rest of the description untouched:
   - **Feature**: only the criteria that were clarified or added, where the ticket keeps its
     criteria (add an `## Acceptance criteria` section only if it has none);
   - **Bug**: only the clarified part, inside the existing steps or expected result;
   - **Task**: only the clarified part of the description.

   If nothing was clarified, do not edit the ticket. Show the change and wait for a yes before
   calling `editJiraIssue`.

The agreed list is "what the change is for" in the review (§5) and what `--test` runs (§8).
