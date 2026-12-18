package multiblock;

/** A block that covers more than one tile in any shape. Sizes are given for rotation 0 (facing right). */
public interface RectBlock{
    int rectWidth();
    int rectHeight();
    /** Rows of the shape as written in JSON, or null for a plain rectangle. */
    String[] shapeRows();
    /** Called during init, once the tiles are known. Width and height become those of the bounding box. */
    void setLayout(Shape layout);
    Shape layout();
    /** Whether the mod that declared this block shipped its own sprite (otherwise a placeholder is drawn). */
    boolean hasSprite();
}
