package UI.Misc;

import UI.Overview.Widgets;
import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayer;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.Timer;

/** Shows that the page is loading, in the middle of the page. */
public class LoadingLayer {
    // A load that ends sooner shows nothing, or it would only flash
    private static final int DELAY = 150;

    private final JLayer<JComponent> layer = new JLayer<>();
    private final JPanel box = new JPanel(new GridBagLayout());
    private final JLabel text = Widgets.Styled("", "font: +2");
    private final JProgressBar progress = new JProgressBar();
    private final Timer delay = new Timer(DELAY, e -> setShown(true));

    public LoadingLayer() {
        delay.setRepeats(false);
        progress.setPreferredSize(new Dimension(200, 4));
        progress.putClientProperty(FlatClientProperties.STYLE, "arc: 999");
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.insets = new Insets(4, 0, 4, 0);
        box.add(text, c);
        box.add(progress, c);
        layer.getGlassPane().setLayout(new GridBagLayout());
        layer.getGlassPane().add(box);
        setShown(false);
    }

    /** The component to put in the window; the page is its view. */
    public JLayer<JComponent> Layer() {
        return layer;
    }

    /** overContent: the page keeps its content meanwhile, so the text gets a background of its own. */
    public void Start(String message, boolean overContent) {
        text.setText(message);
        box.setOpaque(overContent);
        box.putClientProperty(FlatClientProperties.STYLE,
                overContent ? "border: 16,24,16,24,$Component.borderColor,1,12" : "border: 16,24,16,24");
        if (!layer.getGlassPane().isVisible()) {
            delay.start();
        }
    }

    public void Stop() {
        delay.stop();
        setShown(false);
    }

    private void setShown(boolean visible) {
        progress.setIndeterminate(visible); // no animation while hidden
        layer.getGlassPane().setVisible(visible);
    }
}
