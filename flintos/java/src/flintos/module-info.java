
module flintos {
    requires java.base;
    requires transitive flint.drawing;
    exports flint.ui;
    exports flint.media;
    exports flint.system;
    exports flint.internal.drawing to midp;
}
