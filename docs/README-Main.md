# `Main.java` guide

`Main` is the application's starting point. Its only job is to open the GUI.
Keeping the starting class this small makes it clear where execution begins.

## `main(String[] args)`

Java calls this method when you run `java Main`.

`SwingUtilities.invokeLater(...)` asks Swing to create the window on Swing's
event-handling thread. The `Runnable` is a small object with a `run` method.
When Swing runs it, the code creates `VirtualMachineGui` and calls `launch()`.

There is no assembler or VM logic here. See [VirtualMachineGui](README-VirtualMachineGui.md)
for the window and [VirtualMachine](README-VirtualMachine.md) for instruction execution.
