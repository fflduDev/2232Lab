# 2232Lab

Solve data-structures problems in Java in your browser.

## Setup (once)

Install the latest **JDK** (oracle.com/java/technologies/downloads) and **Git** (git-scm.com).

```
git clone <your GitHub Classroom repo URL>
cd <repo folder>
./gradlew bootRun          (Windows: gradlew bootRun)
```

Open **http://localhost:8080**. Stop with Ctrl+C.

## Each week

1. On GitHub, open your repo's **Pull requests** tab and merge **"GitHub Classroom: Sync Assignment"**.
2. Get it: `git pull`
3. Start the site, open the new problem, write your code, click **Run examples**, then **Submit**.
   Your code is saved as you type.
4. Hand it in:
   ```
   git add .
   git commit -m "week 3"
   git push
   ```

A green check on GitHub means every problem passes. Check it yourself with `./gradlew test`.

## For the instructor

Each week: add `problems/weekNN-name/` to the starter repo (copy an example: `Problem.java` has the
title, instructions and tests; `starter/` has the starting files), push, then click
**Sync assignments** in GitHub Classroom. Every student gets a pull request with the new problem.
