import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.JTextField;

/**
 * TEST STAND-IN for javax.swing.JOptionPane (same package as altec.java, so altec uses it instead of the real one).
 * It does not open a window. It answers each dialog from a script, like a user clicking buttons, and logs the text.
 */
public class JOptionPane {
    public static final int ERROR_MESSAGE = 0, INFORMATION_MESSAGE = 1, WARNING_MESSAGE = 2, QUESTION_MESSAGE = 3, PLAIN_MESSAGE = -1;
    public static final int DEFAULT_OPTION = -1, YES_NO_OPTION = 0, YES_NO_CANCEL_OPTION = 1, OK_CANCEL_OPTION = 2;
    public static final int YES_OPTION = 0, NO_OPTION = 1, CANCEL_OPTION = 2, OK_OPTION = 0, CLOSED_OPTION = -1;

    static void fields(Component c, List<JTextField> tf, StringBuilder labels) {
        if (c instanceof JTextField f) tf.add(f);
        if (c instanceof JLabel l && l.getText() != null) labels.append(l.getText()).append(' ');
        if (c instanceof Container k) for (Component x : k.getComponents()) fields(x, tf, labels);
    }

    static String text(Object message) {
        if (message instanceof Component c) {
            StringBuilder sb = new StringBuilder();
            fields(c, new ArrayList<>(), sb);
            return "(form) " + sb.toString().trim();
        }
        return String.valueOf(message).replace("\n", " / ");
    }

    static String[] next(String title, String message) {
        String[] entry = AltecTv.script.poll();
        AltecTv.dialogLog.add("[" + title + "] " + message + "  -> " + (entry == null ? "OK (UNSCRIPTED)" : entry[0]));
        return entry;
    }

    public static void showMessageDialog(Component parent, Object message) { next("Message", text(message)); }

    public static void showMessageDialog(Component parent, Object message, String title, int type) { next(title, text(message)); }

    public static int showConfirmDialog(Component parent, Object message, String title, int optionType) {
        String[] e = next(title, text(message));
        if (e == null) return CLOSED_OPTION;
        if (message instanceof Component c && e.length > 1) {
            List<JTextField> tf = new ArrayList<>();
            fields(c, tf, new StringBuilder());
            for (int i = 1; i < e.length && i - 1 < tf.size(); i++) tf.get(i - 1).setText(e[i]);
        }
        switch (e[0]) {
            case "OK": case "Yes": return OK_OPTION;
            case "No": return NO_OPTION;
            case "Cancel": return CANCEL_OPTION;
            default: return CLOSED_OPTION;
        }
    }

    public static String showInputDialog(Component parent, Object message, String title, int type) {
        String[] e = next(title, text(message));
        if (e == null || !e[0].equals("OK")) return null;
        return e.length > 1 ? e[1] : "";
    }

    public static String showInputDialog(Component parent, Object message, Object initialValue) {
        String[] e = next("Input", text(message) + " [default " + initialValue + "]");
        if (e == null || !e[0].equals("OK")) return null;
        return e.length > 1 ? e[1] : "";
    }
}
