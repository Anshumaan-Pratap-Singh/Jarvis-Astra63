# Jarvis tracker

What is done and what is left. Updated on 22 December 2026 at 17:05.

A box is ticked only when it works on the owner's phone, or when a phone isn't needed to prove it. "Built" means that the tests pass but nobody has seen it work on the phone yet. Measurements and test evidence are in [PLANS.md](PLANS.md).

## Now: 0.4.1

- [ ] Fast release build, to fix the lag (built, being tested)
- [ ] Right font weights on HyperOS (built, being tested)
- [ ] Charts without numbers, such as "draw a random histogram", drawn by the app itself (built, being tested)
- [ ] "Yes, go ahead" draws the picture that Jarvis offered (built, being tested)
- [ ] Speed report in Settings (built, being tested)
- [ ] Sent to the owner

## Next: 0.4.2

- [ ] Five voices to switch between at any time (built, being tested)
  - [x] Samples recorded, and the owner chose four
  - [ ] **Jarvis**, the phone's own voice, and **Arthur, Clara, Iris and Theo**, one 145 MB download
  - [ ] No pauses on the phone. Jarvis drops to a quicker setting, and then to the phone's own voice, if there are any
- [ ] Free weather from Open-Meteo, so that forecasts don't use up web searches (built, being tested)
- [ ] Backup free searches when Tavily reaches its limit: Firecrawl, then live Wikipedia (built, being tested)
- [ ] See a web search succeed. None has been seen to so far

## After that

- [ ] A large library of ready-made pictures for common topics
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
- [ ] Is the lag gone? (0.4.1)
- [ ] A random histogram looks right (0.4.1)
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
| The app is laggy | Expected to be fixed in 0.4.1, because 0.4.0 was a debug build |
| The downloaded British voice pauses | Four lighter voices replace it in 0.4.2. Until then, remove it: the phone's own voice has no pauses |
| Web search says that it has reached its limit | Waiting for the backup searches |
| Pictures without a formula, numbers or a ready-made version are often wrong | Waiting for the larger library |
| The emulator can't test a spoken question | Its microphone gives no sound, so only the phone can show it |

## Test runs

| Run | What | Result |
| --- | --- | --- |
| [51103227470](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51103227470) | Before 0.4.0 | Opened, spoke, chatted, switched models, rang a timer and stopped. Then failed because of a mistake in the test itself, now fixed. Clearing the chat and memory were not reached |
| [51106123208](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51106123208) | 0.4.0 | Opened and spoke. The long chat test is still running |
| [51116212912](https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/actions/runs/51116212912) | 0.4.1 | Built, with all tests passing. The emulator is running |
