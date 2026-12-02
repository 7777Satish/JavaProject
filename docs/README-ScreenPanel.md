# `ScreenPanel.java` guide

`ScreenPanel` is the Swing component that draws the VM's 20 by 20 display. It
does not execute instructions; it only reads display values from the VM's RAM
and draws colored squares.

## Constants and field

- `CELL_SIZE` is the pixel width and height of one display cell.
- `PALETTE` maps the values 0 through 3 to black, gray, white, and red.
- `vm` is the virtual machine whose video RAM is displayed.

## Constructor

The constructor remembers the VM, chooses a preferred size of 20 cells by 20
cells, sets a black background and border, and makes the component focusable so
it can receive keyboard input.

## `paintComponent(Graphics graphics)`

Swing calls this method when the component needs to be drawn. It first clears
the component, then visits every `(x, y)` display cell. The cell's RAM address
is `VRAM_START + y * GRID_SIZE + x`. The method looks up the color and draws a
slightly smaller rectangle so the grid border remains visible.

Unknown color numbers are drawn white.
