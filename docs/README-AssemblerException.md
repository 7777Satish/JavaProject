# `AssemblerException.java` guide

This class represents a problem in assembly source. It extends
`RuntimeException`, which is Java's standard way to report an error that stops
the current operation.

## Constructor

`AssemblerException(int lineNumber, String message)` adds the source line
number to the message. For example, an invalid instruction on line 4 is shown
as `Line 4: Unknown instruction: ...`.

`Assembler` throws this exception for invalid instructions, labels, registers,
operand counts, and values. The GUI catches it while assembling and displays
the message in the status bar.
