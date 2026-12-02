# `VirtualMachine.java` guide

`VirtualMachine` is the simulated computer. It owns the RAM, registers, flags,
stack, and program counter, and executes one instruction whenever `step()` is
called.

## Memory and registers

- `ram` has 4096 integer cells.
- `reg` contains 32 registers, `R0` through `R31`.
- `prevReg` is a snapshot from before the last instruction. The GUI compares it
  with `reg` to mark registers that changed.
- `pc` selects the next instruction.
- `sp` tracks the call stack.
- `zeroFlag` and `lessFlag` remember the last comparison.
- `halted` tells the GUI that `HLT` was executed.
- `cycles` counts executed instructions.

The address constants define the stack, keyboard port, random-number port, and
video memory locations. Their full map is in the main [project guide](../README.md#memory-map).

## `reset()`

Clears RAM and registers, then restores the VM's starting values. The random
generator itself does not need resetting.

## `loadProgram(int[] program)`

Resets the VM, checks that code fits in the first 2048 RAM cells, and copies
the program there.

## Keyboard methods

`setKeyPort` stores a key value for a running assembly program to read.
`getKeyPort` lets the GUI display the current key value.

## `readMem` and `writeMem`

Both methods check that an address is in RAM. Reading the keyboard port returns
the current key value. Reading the random port generates a number from 0 to
399. All other reads return the RAM cell. Writes update RAM, and writing the
keyboard port also updates its current value.

## `checkAddress(int address)`

Rejects negative addresses and addresses greater than or equal to `RAM_SIZE`.
This prevents an instruction from reading or writing outside the VM's memory.

## `step()`

Runs one instruction:

1. Return immediately if the VM has halted.
2. Check that the program counter points inside RAM.
3. Copy current registers to `prevReg`.
4. Read the instruction word at `pc`, then advance `pc`.
5. Split the word into its instruction number, register, and argument.
6. Look up the instruction with `Opcode.fromCode`, increase the cycle count,
   and perform the instruction in a `switch`.

Arithmetic changes registers. `CMP` and `CMPI` update the flags. Jump
instructions may change `pc`. `CALL` saves the return address on the stack and
`RET` gets it back. `WAIT` returns its delay to the GUI; `HLT` marks the VM as
stopped. Invalid memory, stack, divide-by-zero, and instruction conditions
report errors.
