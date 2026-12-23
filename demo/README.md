# Demo data

Fills your local stack with realistic data for a demo, then clears it when you're done.

You need Docker Desktop, Python 3, and `infrastructure/docker/.env` filled in (copy `.env.example`), including
`ADMIN_EMAIL` and `ADMIN_PASSWORD`. On Windows, follow [the Windows steps](#on-windows).

| Command (from the repo root) | Does |
|---|---|
| `make demo` or `demo/demo.sh start` | Starts the stack if needed and loads the data |
| `demo/demo.sh status` | Shows what is loaded |
| `make demo-clear` or `demo/demo.sh clear` | Deletes everything and restarts empty, in about 2 minutes. Asks first |

**`clear` wipes your whole local stack**, including accounts and courses you made yourself. Nobody can log in until
it has restarted, so don't run it right before presenting.

## On Windows

1. Open Docker Desktop and wait until it says it is running.
2. Open **Git Bash** from the Start menu. It comes with Git for Windows. Don't use PowerShell or Command Prompt:
   typing `bash` there often opens WSL, which can't see Docker Desktop until you connect them.
3. Go to the repo folder and check that `docker ps` works.
4. Run the script directly, because `make` usually isn't installed:
   ```bash
   bash demo/demo.sh start
   ```
   When you're finished with the data, `bash demo/demo.sh clear` wipes it.

- **Python:** if it's missing, install it from https://www.python.org/downloads/ and open a new terminal.
- **If you prefer WSL:** in Docker Desktop, open Settings > Resources > WSL integration and switch on your distro.

## Who you can log in as

Open http://localhost:3000. Everyone's password is `Password123`. These accounts are for local demos only.

| Login | Role | What they show |
|---|---|---|
| `tina@lms.demo` | Trainer | Java Basics with a quiz, and Kafka Deep Dive, still a draft |
| `omar@lms.demo` | Trainer | Docker for Beginners, SQL for Analysts, and What's New in Java 8, archived |
| `leo@lms.demo` | Learner | Halfway through Java Basics |
| `maya@lms.demo` | Learner | Finished Java Basics, halfway through Docker for Beginners |
| `ben@lms.demo` | Learner | Failed the Java Basics quiz once, then passed and finished. Enrolled in SQL for Analysts |
| `ana@lms.demo` | Learner | Finished Java Basics, and her review waits for an admin to approve it. Her Docker for Beginners review was rejected |
| `nina@lms.demo` | Learner | Deactivated, so logging in is refused |

The admin is the `ADMIN_EMAIL` and `ADMIN_PASSWORD` from your `.env`.

The data is created through the gateway, the way real users would, so the Kafka events are sent and every service
agrees. It is separate from `APP_SEED_ENABLED`, which loads sample rows into single services.

## What it covers

| Module | Included |
|---|---|
| M1 Users | All three roles, and a deactivated account |
| M2 Courses | Published, draft and archived courses in three categories |
| M3 Content | Text, video, PDF and link lessons, required and optional, with learners at different progress |
| M4 Enrollment and quizzes | Enrollments in progress and completed, and a quiz limited to 3 attempts, with passed and failed attempts |
| M5 Reviews | Approved, pending and rejected reviews |
| M6 Notifications and reports | Inbox messages from all of the above, and a filled-in admin report |

The video and PDF lessons load from YouTube and Oracle, so they need internet access.

## Walkthrough

A story that fits this data, on http://localhost:3000. Load the data at least 10 minutes before you present.

| Step | Log in as | Do this | What it shows |
|---|---|---|---|
| 1 | Nobody | Open the course list. Java Basics has 4.5 stars from 2 reviews | Anyone can browse published courses (M2, M5) |
| 2 | `tina@lms.demo` | Open the lessons (text, video, PDF and link) and quiz of Java Basics, then the draft, Kafka Deep Dive | Trainers build courses, and drafts stay out of the public list (M2, M3, M4) |
| 3 | `leo@lms.demo` | Open Java Basics at 50%. Finish **Classes and objects**, then **Lists and maps** | Progress goes to 75%, then 100% of the required lessons (M3) |
| 4 | `leo@lms.demo` | Take the quiz. The answers are **The JVM** and **A Map** | Every required lesson plus a passed quiz completes the course (M4) |
| 5 | `leo@lms.demo` | Open the inbox, then review the course | Kafka events reached the notification and review services (M5, M6) |
| 6 | Admin | Approve Ana's review, then open the report | Only approved reviews are public and count in the rating (M1, M5, M6) |

- Steps 3 to 6 change the data, so they work once per load. After practicing, run `make demo-clear` and `make demo`.
- Wait a few seconds between steps 4 and 5. The inbox and the review option catch up over Kafka.
- Short on time? Steps 3 and 4 alone show lessons, progress, the quiz and course completion.

## Calling the API from a terminal

```bash
source demo/terminal.sh    # needs jq
```

This makes a new trainer, learner and published course, and sets `TRAINER` and `LEARNER` (login tokens), `COURSE`,
`GW` and `KAFKA`. For example:

```bash
curl -s $GW/api/v1/courses/$COURSE/modules -H "Authorization: Bearer $TRAINER" | jq
```

The tokens last 15 minutes. The gateway allows 20 logins and sign-ups a minute, so running this right after
`make demo` can pause for up to a minute.

## If it doesn't start

- **It can't find or reach Docker:** the script prints what Docker says. Check that `docker ps` works in the same
  terminal. In WSL, switch on your distro in Docker Desktop under Settings > Resources > WSL integration.
- **A port is already in use:** the stack needs 3000, 3307, 8080, 8761, 8888 and 9092. Stop whatever is using it.
- **Some containers did not start:** give Docker Desktop at least 8 GB of memory under Settings > Resources.
