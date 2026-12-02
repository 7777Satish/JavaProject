import java.awt.*;
import javax.swing.*;
import javax.swing.border.*;

/**
 * Draws the VM's 20 by 20 pixel display.
 */
public class ScreenPanel extends JPanel {
    private static final int CELL_SIZE = 20;

    private static final Color[] PALETTE = {
        Color.BLACK,
        new Color(200, 200, 200),
        Color.WHITE,
        new Color(255, 59, 48)
    };

    private final VirtualMachine vm;

    public ScreenPanel(VirtualMachine vm) {
        this.vm = vm;
        int size = VirtualMachine.GRID_SIZE * CELL_SIZE;
        setPreferredSize(new Dimension(size, size));
        setMinimumSize(new Dimension(size, size));
        setBackground(Color.BLACK);
        setBorder(new LineBorder(new Color(60, 60, 60), 1));
        setFocusable(true);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);

        int gridSize = VirtualMachine.GRID_SIZE;
        for (int y = 0; y < gridSize; y++) {
            for (int x = 0; x < gridSize; x++) {
                int address = VirtualMachine.VRAM_START + y * gridSize + x;
                int colorNumber = vm.ram[address];

                Color color = Color.WHITE;
                if (colorNumber >= 0 && colorNumber < PALETTE.length) {
                    color = PALETTE[colorNumber];
                }

                graphics.setColor(color);
                graphics.fillRect(
                        x * CELL_SIZE + 1,
                        y * CELL_SIZE + 1,
                        CELL_SIZE - 2,
                        CELL_SIZE - 2);
            }
        }
    }
}
