# `VirtualMachineGui.java` guide

This class creates the application window and connects buttons and keyboard
input to the assembler and VM. The assembler and VM do the actual work; the GUI
collects the user's input and displays the results.

## Fields

- `assembler` converts the editor text to machine code.
- `vm` contains the running computer state.
- `editor`, `screenPanel`, `registerView`, and `ramView` are the main display
  components.
- `statusLabel` displays progress and errors; `hudLabel` shows CPU counters.
- `addressToLine` maps VM instruction addresses back to editor lines.
- `ramViewOffset` chooses which 32 memory cells the inspector displays.
- `running` and `runId` let the GUI stop an older background run when a new
  run starts or the user pauses.
- `linePainter` highlights the current source instruction.

## Starting and building the window

`launch()` creates the frame and asks helper methods to build the toolbar,
editor, display, and inspector. It adds those panels to the frame, connects
keyboard input, fills in the initial values, and shows the window.

The `create...` methods group related visual components:

- `createTopBar()` creates the preset menu and Run, Pause, Step, and Reset
  buttons, then connects each button to the matching action.
- `createEditorPanel()` builds the assembly text area and its scroll pane.
- `createCenterPanel()` builds the pixel display and its labels.
- `createRightPanel()` builds the register view and RAM inspector.
- `createStatusLabel()` creates the bottom status text.
- `addRamJumpButton()` adds one shortcut that changes the RAM inspector's
  starting address.

The `ActionListener` objects describe what should happen when a button or
selection changes. This is how Swing reports user actions to the program.

## Presets and controls

- `loadPreset(...)` puts the selected example in the editor and resets the VM.
- `togglePause()` stops the run loop or starts it again.
- `stepOnce()` assembles if needed, runs one instruction, and reports errors.
- `resetVm()` clears machine state and the source-line highlight.
- `assembleAndLoad()` converts the editor text and loads the resulting code.
- `handleKey(...)` maps W/up, S/down, A/left, and D/right to values 1 through 4
  in the keyboard input port.
- `addKeyboardControls()` listens for key presses on the display and elsewhere
  in the window, except while the editor has focus.

## Running instructions

`startRunLoop()` starts a background CPU thread so an animated program does not
freeze the window. It gives each run a number. `stopVm()` changes that number;
an old run loop sees the mismatch and exits.

`runInstructions(...)` repeatedly calls `vm.step()`. If an instruction is
`WAIT`, the thread sleeps for the returned number of milliseconds. To keep a
program with a tight loop from using all the CPU and preventing screen updates,
the thread also pauses briefly after 4000 quick instructions.

Swing components should be updated on Swing's event thread. The run loop uses
`SwingUtilities.invokeLater(...)` to schedule screen and status updates safely.

## Updating the display

- `highlightCurrentLine()` uses `addressToLine` to highlight the current
  instruction in the editor.
- `refreshViews()` repaints the display, formats the register values, and
  shows 32 RAM cells starting at the selected offset.
- `setStatus(...)` sets the status message and its color.
- `makeButton(...)` and `styleCombo(...)` apply the shared dark theme.
