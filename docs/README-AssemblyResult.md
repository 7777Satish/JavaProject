# `AssemblyResult.java` guide

`AssemblyResult` is a simple container for the three things produced by the
assembler. It uses ordinary fields and a constructor instead of a Java record,
so each part can be followed using familiar class syntax.

## Fields

- `machineCode`: one integer for every assembled instruction.
- `addrToLine`: for each machine-code address, the original editor line number.
  The GUI uses this to highlight the instruction currently selected by the PC.
- `labels`: each label name and its instruction address.

## Constructor

The constructor receives the three completed results and saves them in the
fields. The assembler creates this object after both passes finish. The GUI
then uses `machineCode` and `addrToLine`; labels are useful to inspect or test
the assembler output.
