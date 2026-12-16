package id.takik.app;

enum Gesture {
    TAP("tap", "Ketuk sekali", "none"),
    DOUBLE("double", "Ketuk dua kali", "torch"),
    LONG("long", "Tekan lama", "screenshot"),
    LEFT("left", "Geser ke kiri", "none"),
    RIGHT("right", "Geser ke kanan", "none"),
    UP("up", "Geser ke atas", "none"),
    DOWN("down", "Geser ke bawah", "notifications");

    final String key, label, defaultAction;

    Gesture(String key, String label, String defaultAction) {
        this.key = key;
        this.label = label;
        this.defaultAction = defaultAction;
    }
}
