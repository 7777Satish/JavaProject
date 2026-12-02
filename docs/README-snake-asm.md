# `programs/snake.asm` guide

This file is a separate, small assembly example. It is not the Snake game
preset: it fills five adjacent cells in video memory with color value `1`, then
halts.

## What it does

1. `LDI R0, 3696` points `R0` at the first display cell.
2. `LDI R1, 3701` sets the address just after the five cells to fill.
3. `LDI R2, 1` chooses color value `1`.
4. `LOOP` compares the current address with the end address.
5. If they match, `JZ DONE` skips to the end.
6. Otherwise, `ST [R0], R2` colors the cell, `ADDI R0, 1` advances to the
   next cell, and `JMP LOOP` repeats.
7. `HLT` stops the program.

The comments show instruction addresses for this exact listing. If you add or
remove instructions, those numbers will no longer match.

To try the file, copy its text into the GUI's assembly editor and choose
**Assemble & Run**.
