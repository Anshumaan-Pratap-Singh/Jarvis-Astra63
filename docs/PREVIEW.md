# Jarvis Test 0.4.6, preview 26

Jarvis Test for 64-bit ARM phones with Android 10 or newer. Install it over an earlier Jarvis Test preview to keep your chats, memories and models.

## New in this preview

- **Jarvis starts speaking sooner and pauses less.** He now says as much of a sentence as his voice can make in time, up to a comma where he can, instead of waiting for whole sentences.
- **Thinking comes first.** While the language model works, it has the graphics chip to itself and the processor draws the character. If you had picked the graphics chip for both, Jarvis goes back to Automatic once and says so in the chat. You can switch it back.
- **Drawing the character takes the processor 34 to 41% less work**, with the same picture.
- **Jarvis finds out what the drawing costs on your phone.** The first eight long answers with each model alternate between 60 and 30 pictures a second. He stays at 30 while thinking only if the model gets at least 8% faster.
- **Answers that use your memories begin sooner**, because each memory is judged with less work.
- **A typed question is answered sooner.** Jarvis begins to think as soon as you stop typing, before you tap Send. If you go on, he throws that away.
- **"Find the fastest setup" looks for quick answers first**, and then for a smooth character.
- **29 more words and names are said right**, such as Leicester, Zurich, Ottawa, karate, suite and indictment.

## Tested

All tests on the computer passed, and this version answered questions and drew pictures on an Android emulator and on a real ARM machine. On that machine the first sound came within 0.1 s of tapping Send, because the question had stood there for a few seconds and the answer was already begun. Without such a pause it takes longer. None of this has been measured on a phone yet. This is a development build, so expect faults.

After a question by voice, the speed report in the settings shows how long you waited, what Jarvis did in that time, and what the drawing costs. A picture of it helps to make the next one faster.

Images are made by SD-Turbo. Powered by Stability AI.
