# Tiny 32-bit Virtual Machine

This project is a small computer built in Java. It has three main parts:

1. **Assembler**: reads assembly text such as `LDI R0, 5` and turns it into numbers.
2. **Virtual machine (VM)**: reads those numbers and carries out their instructions.
3. **GUI**: lets you edit a program, run it, and look at the screen, registers, and memory.

The project is intentionally split into small Java files. You do not need to know
advanced Java to follow it: most of the code uses classes, fields, methods,
arrays, loops, and `switch` statements.

## What you need

- Java 11 or later for the quick `java Main.java` command. Java 8 can use the
  separate compile commands below.
- A desktop environment that can open Swing windows.

The app uses Java's built-in Swing and AWT libraries. It does not need external
libraries or a package manager.

## Build and run

Open a terminal in the project folder and run:

```text
java Main.java
```

Java's source-file launcher compiles and runs the program without leaving
`.class` files in the project folder. This project has multiple Java files;
run the command from the folder containing them.

If you have Java 8, or prefer to compile first, compile into a separate
`build` folder and run from there:

```text
New-Item -ItemType Directory -Force build
javac -d build *.java
java -cp build Main
```

To compile and run the small automated checks instead:

```text
New-Item -ItemType Directory -Force build
javac -d build *.java tests\SmokeTest.java
java -cp build SmokeTest
```

The test program checks label addresses, basic instructions, all three built-in
programs, and the Fibonacci program's output. The `.gitignore` file keeps
compiled files and the `build` folder out of Git.

## Use the application

The window contains:

- **Assembly editor** on the left. Edit the text here.
- **Display** in the middle. It shows the VM's 20 by 20 video memory.
- **Registers and RAM inspector** on the right. Use Code, Heap, MMIO, and VRAM
  to jump to common memory regions.
- **Status bar** along the bottom. Assembly and runtime errors appear here.

Buttons:

- **Assemble & Run**: assemble the editor text, reset the VM, and run it.
- **Pause / Resume**: pause the current run or continue it.
- **Step (1)**: run one instruction. If there is no loaded program, this first
  assembles the editor contents.
- **Reset**: clear the VM and stop the current run.

Choose Snake, Bouncing Pixel, or Fibonacci from the preset menu. Snake accepts
WASD or the arrow keys when the editor does not have keyboard focus.

## How a program runs

1. The assembler removes comments and blank lines, and records labels such as
   `LOOP:`.
2. A second assembler pass checks instructions and operands, then encodes each
   instruction as one 32-bit integer.
3. The VM loads the resulting integers at RAM address zero.
4. Each call to `VirtualMachine.step()` reads one instruction, updates the
   registers, memory, flags, or program counter, and returns.
5. The GUI displays the state. `WAIT` tells the run loop how long to pause so
   animations can be seen.

## The machine in plain language

### Registers and counters

- There are 32 registers, named `R0` through `R31`. A register stores one
  integer.
- `PC` (program counter) is the address of the next instruction.
- `SP` (stack pointer) is used by `CALL` and `RET`.
- The zero flag is set by `CMP` or `CMPI` when the compared values are equal.
- The less-than flag is set by those comparisons when the left value is smaller.
- The cycle count increases once for each executed instruction.

The GUI shows registers `R0` through `R19`; the other registers still exist and
are available to programs.

### Memory map

RAM has 4096 integer cells:

| Addresses | Use |
| --- | --- |
| `0` to `2047` | Program code |
| `2048` to `3692` | General storage, including the example programs' data |
| `3693` | Stack starts here |
| `3694` | Keyboard input port |
| `3695` | Random-number port; reads return a number from 0 to 399 |
| `3696` to `4095` | 20 by 20 display memory |

The display uses four color values: `0` black, `1` light gray, `2` white, and
`3` red. Pixel `(x, y)` is stored at `3696 + y * 20 + x`.

### Instruction word

Every instruction is one 32-bit integer:

```text
bits 31-24: instruction number
bits 23-16: first register number
bits 15-0:  argument (register number, value, or address)
```

The assembler accepts decimal numbers and Java-style integer prefixes, such as
`0x10` for hexadecimal. Immediate values must fit in 16 bits.

### Instruction list

| Instruction | Meaning |
| --- | --- |
| `NOP` | Do nothing |
| `LDI Rn, value` | Put a number in a register |
| `MOV Rn, Rm` | Copy one register to another |
| `LD Rn, [Rm]` | Read memory at the address in `Rm` |
| `ST [Rn], Rm` | Write `Rm` to the memory address in `Rn` |
| `ADD Rn, Rm` / `ADDI Rn, value` | Add a register or number to `Rn` |
| `SUB Rn, Rm` | Subtract `Rm` from `Rn` |
| `MUL Rn, Rm` | Multiply `Rn` by `Rm` |
| `DIV Rn, Rm` / `MOD Rn, Rm` | Divide or find the remainder; zero divisor is an error |
| `CMP Rn, Rm` / `CMPI Rn, value` | Compare values and set the flags |
| `JMP label` | Jump unconditionally |
| `JZ`, `JNZ`, `JL`, `JG` | Jump based on the comparison flags |
| `CALL label` / `RET` | Save a return address on the stack, then return to it |
| `WAIT milliseconds` | Pause the GUI run loop for that many milliseconds |
| `HLT` | Stop the VM |

Memory operands use square brackets. For example, `LD R0, [R1]` reads from the
address stored in `R1`. `ST [R1], R0` writes the value in `R0` to that address.

## Project files

The project has one short guide for every Java source file and the included
assembly sample:

- [Main.java](docs/README-Main.md) - application entry point.
- [Opcode.java](docs/README-Opcode.md) - instruction names and numeric codes.
- [AssemblyResult.java](docs/README-AssemblyResult.md) - assembler output.
- [AssemblerException.java](docs/README-AssemblerException.md) - readable source errors.
- [Assembler.java](docs/README-Assembler.md) - source parsing and machine-code creation.
- [VirtualMachine.java](docs/README-VirtualMachine.md) - registers, memory, and instruction execution.
- [ProgramExamples.java](docs/README-ProgramExamples.md) - built-in assembly examples.
- [ScreenPanel.java](docs/README-ScreenPanel.md) - 20 by 20 display.
- [VirtualMachineGui.java](docs/README-VirtualMachineGui.md) - window and controls.
- [SmokeTest.java](docs/README-SmokeTest.md) - simple checks for the assembler and VM.
- [snake.asm](docs/README-snake-asm.md) - standalone assembly example in `programs`.

## Making a small assembly program

```text
LDI R0, 6
LDI R1, 7
MUL R0, R1
LDI R2, 2048
ST [R2], R0
HLT
```

This puts `6` in `R0`, puts `7` in `R1`, multiplies them, then stores `42` in
RAM address `2048`. Click **Heap** in the RAM inspector to see that address.

Labels mark instruction addresses, and semicolons start comments:

```text
LOOP: ADDI R0, -1
      CMPI R0, 0
      JNZ LOOP
      HLT
```

The assembler reports errors with the original source line number to make them
easier to find.
