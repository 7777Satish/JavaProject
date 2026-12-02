import javax.swing.*;

/**
 * Starts the desktop application.
 */
public class Main {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                new VirtualMachineGui().launch();
            }
        });
    }
}
