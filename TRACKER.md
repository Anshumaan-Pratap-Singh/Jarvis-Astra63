# Jarvis tracker

What is done and what is left. Updated on 22 December 2026 at 20:50.

A box is ticked only when it works on the owner's phone, or when a phone isn't needed to prove it. "Built" means that the tests pass but nobody has seen it work on the phone yet. Measurements and test evidence are in [PLANS.md](PLANS.md).

## Now: 0.4.5

- [ ] A stray second curve that could stay on top of a graph when the words above it were long (fixed, being tested)

## Being made

- [ ] About 200 more ready-made pictures, many for Probability 1, Analysis 1 and Sets and Numbers. The first attempt stopped without saving anything, so it starts again

## Sent, waiting for the owner's verdict

**0.4.4**

- [ ] No more crash on questions. The emulator drew three graphs, answered a question, spoke and switched voices
- [ ] Try the microphone again without sound effects when it hears only silence

**0.4.3**

- [ ] Graphs of arcsine, arctan, sinh and similar, drawn exactly however they are heard
- [ ] One short line with a picture, and an explanation only when asked
- [ ] "Drew" and "drawer" count as "draw"
- [ ] No empty promises: if a model says that it is drawing something, the app draws it. For timers, alarms, reminders and searches, the app asks "Shall I…?", and yes does it
- [ ] "That is not the graph of…", "I'm waiting" and "I can't see it" draw it again
- [ ] Sharper hearing: an optional 663 MB download that hears each sentence a second time
- [ ] Maths words put right, such as Cauchy, Poisson, Bayes and Riemann

**0.4.2**

- [ ] Five voices to switch between: **Jarvis**, the phone's own voice, and **Arthur, Clara, Iris and Theo**, one 145 MB download. No pauses?
- [ ] Free weather from Open-Meteo
- [ ] Backup free searches when Tavily reaches its limit: Firecrawl, then live Wikipedia. All of them answered from GitHub, but no search has been seen to work inside the app

**0.4.1**

- [ ] Is the lag gone, now that it is a fast build?
- [ ] A random histogram looks right
- [ ] "Yes, go ahead" draws the picture that Jarvis offered
- [x] Bold text looks right on HyperOS
- [ ] Speed report in Settings: a screenshot after a few replies

## After that

- [ ] Better pictures from the models. On 56 unseen requests, the best model (Gemma 4 E4B) showed what was asked for in 30, and the others in 10 to 20
- [ ] Tune anything that the speed report shows on the phone
- [ ] Merge into `main` once the builds pass
- [ ] Better memory search: 83% of unseen questions found the right memory by keyword, and the target is 90%. The optional model that should help has not been scored
- [ ] Accessibility review
- [ ] Bring PLANS.md, AGENTS.md and SPEC.md up to date with the redesign, pictures and search

## Checks that only the phone can give

- [x] Installs and runs without crashing (0.4.0)
- [x] Hears a spoken question
- [x] Speech without pauses, with the phone's own voice
- [x] Draws x³ − 3x and a pendulum
- [ ] Is recognition better with sharper hearing? (0.4.3)
- [ ] **Stop** silences speech at once
- [ ] A timer rings with the phone locked, and an alarm survives a restart
- [ ] Remembers a fact after closing the app, and forgets it when asked
- [ ] Offline Wikipedia answers a question in aeroplane mode
- [ ] Fifteen minutes of real conversation without heat or slowing

## Done

- [x] Four models that can be switched during a chat: Gemma 4 E2B, Gemma 4 E4B, Qwen3 1.7B and LFM3 1.7B
- [x] Speed tests of all four on the owner's phone
- [x] Listening, speaking, timers, alarms, reminders, memory and offline Wikipedia: all built
- [x] Speech that starts while the reply is still being written
- [x] The Thread design
- [x] Interactive pictures: graphs, diagrams and simulations
- [x] Longer answers, of about five to eight sentences
- [x] The crash after speaking, fixed in 0.4.0

## Known problems

| Problem | State |
| --- | --- |
| The app is laggy | 0.4.1 is a fast build. Waiting for the owner's verdict |
| The downloaded British voice paused | Four lighter voices replaced it in 0.4.2 |
| Jarvis mishears, and once said that it couldn't hear anything | Sharper hearing in 0.4.3. A Bluetooth microphone may be part of it |
| Models say that they have done things they can't do | The app puts it right in 0.4.3 |
| Web search says that it has reached its limit | Backup searches in 0.4.2 |
| Pictures without a formula, numbers or a ready-made version are often wrong | Waiting for the larger library |
| The emulator can't test a spoken question | Its microphone gives no sound, so only the phone can show it |

## Test runs

| Run | What | Result |
| --- | --- | --- |
| [51103227470](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51103227470) | Before 0.4.0 | Opened, spoke, chatted, switched models, rang a timer and stopped. Then failed because of a mistake in the test itself, now fixed. Clearing the chat and memory were not reached |
| [51106123208](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51106123208) | 0.4.0 | Opened and spoke. The long chat stopped when a reply reached the time limit on the slow emulator. The test now tries again |
| [51116212912](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51116212912) | 0.4.1 | Built, opened and spoke. The long chat reached the time limit on the slow emulator |
| [51118191791](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51118191791) | 0.4.2 | Built, opened, spoke, downloaded the four voices, spoke as Arthur and went back to Jarvis. The long chat stopped at a mistake in the test, since fixed |
| [51126118545](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51126118545) | 0.4.3 | Built, opened, spoke and switched voices. **Crashed on the first question on the owner's phone**, which the emulator had not reached |
| [51131843156](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51131843156) | 0.4.4 | Built, drew three graphs, answered, spoke, switched voices, chatted with two models, rang a timer and stopped. Then a reply reached the time limit on the slow emulator, and the finger test touched beside the graph. Both are faults of the tests, now fixed |
