# Real-code check (TV-01 to TV-17)

`AltecTv.java` runs the real `src/altec.java` and answers its pop-up dialogs from a script.
`JOptionPane.java` is a **stand-in** for the Swing class of the same name. It must stay in this folder.
**Never copy it into `src/`**, because the real program would then use the stand-in and show no dialogs.

Run from the repository root (Java 17 or newer). The test deletes the `ALTEC` folder inside `user.home`,
so it only runs when the path contains `altec_test`:

    javac -d out_test src/altec.java tests/real-code-check/*.java
    java -Djava.awt.headless=true -Duser.home=/tmp/altec_test_home -cp out_test AltecTv

On Windows use a path such as `-Duser.home=C:\temp\altec_test_home`.
