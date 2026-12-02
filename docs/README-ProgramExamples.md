# `ProgramExamples.java` guide

This class stores the three assembly listings shown in the preset menu. The
assembly is kept in Java strings so the program can load a preset without
depending on the folder from which it was launched.

`String.join("\n", new String[] { ... })` joins each source line with a newline.
Each item in the array is one line of assembly, which makes the examples easy
to read and edit without Java text-block syntax.

## `SNAKE`

An assembly-language Snake game. It uses RAM cells starting at `2048` as a
ring-buffer list of body positions, reads keyboard values from the keyboard
port, picks food through the random-number port, and draws through video RAM.
The score is kept in `R11`.

## `BOUNCE`

Moves a pixel over the 20 by 20 display, reverses direction at the edges, and
uses `WAIT` so the GUI can show the movement.

## `FIBONACCI`

Writes 15 Fibonacci numbers to RAM starting at address `2048`. Choose Heap in
the RAM inspector to see the result. It is also used by `SmokeTest`.

The [assembler guide](README-Assembler.md) explains the instruction notation.
