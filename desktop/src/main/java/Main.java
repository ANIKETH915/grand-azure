/** Starts the hotel's staff desktop. All records live in the shared backend; nothing is kept on this computer. */
public final class Main {
    private Main() {}

    public static void main(String[] args) {
        ui.connected.ConnectedWorkspace.launch();
    }
}
