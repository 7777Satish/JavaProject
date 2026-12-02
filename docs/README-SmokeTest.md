# `tests/SmokeTest.java` guide

`SmokeTest` is a small test program that checks the core behavior without
opening a GUI. It uses a `check` method that throws `AssertionError` when an
expected result is wrong.

Run it from the project folder after compiling:

```text
mkdir build
javac -d build *.java tests\SmokeTest.java
java -cp build SmokeTest
```

## Tests

- `testAssemblerLabels()` checks instruction count, label addresses, jump
  targets, and source-line mapping.
- `testVirtualMachineInstructions()` runs simple arithmetic, writes the result
  to RAM, checks the delay returned by `WAIT`, and checks that `HLT` halts.
- `testBuiltInPrograms()` assembles all three presets, runs Fibonacci, and
  checks the 15 numbers stored in memory.
- `check(...)` stops the test immediately and explains which expectation failed.

The test class is intentionally standalone, so it does not require adding a
testing framework to the project.
