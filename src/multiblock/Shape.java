package multiblock;

/**
 * The tiles a block covers, for all four rotations. A rectangle is simply a shape with every tile filled.
 * In each rotation, cell (0, 0) is the lower left corner of the bounding box.
 */
public class Shape{
    public final int[] w = new int[4], h = new int[4];
    /** The anchor cell: the filled cell closest to the middle. The game stores the building on this tile. */
    public final int[] ax = new int[4], ay = new int[4];
    public final boolean[][][] filled = new boolean[4][][];
    /** Whether the exact middle of the bounding box is covered, per rotation. */
    public final boolean[] middle = new boolean[4];
    public final int count;

    private Shape(boolean[][] base){
        int total = 0;
        for(boolean[] column : base){
            for(boolean cell : column){
                if(cell) total++;
            }
        }
        count = total;

        filled[0] = base;
        for(int r = 0; r < 4; r++){
            w[r] = filled[r].length;
            h[r] = filled[r][0].length;
            if(r < 3){
                //turn a quarter counter-clockwise
                boolean[][] next = new boolean[h[r]][w[r]];
                for(int x = 0; x < w[r]; x++){
                    for(int y = 0; y < h[r]; y++){
                        next[h[r] - 1 - y][x] = filled[r][x][y];
                    }
                }
                filled[r + 1] = next;
            }

            //for rectangles this gives (w - 1) / 2, (h - 1) / 2, so saves from older versions still line up
            float best = Float.MAX_VALUE;
            for(int x = 0; x < w[r]; x++){
                for(int y = 0; y < h[r]; y++){
                    if(!filled[r][x][y]) continue;
                    float dx = x - (w[r] - 1) / 2f, dy = y - (h[r] - 1) / 2f;
                    if(dx * dx + dy * dy < best){
                        best = dx * dx + dy * dy;
                        ax[r] = x;
                        ay[r] = y;
                    }
                }
            }

            middle[r] = filled[r][(w[r] - 1) / 2][(h[r] - 1) / 2] && filled[r][w[r] / 2][h[r] / 2]
                && filled[r][(w[r] - 1) / 2][h[r] / 2] && filled[r][w[r] / 2][(h[r] - 1) / 2];
        }
    }

    public boolean rectangle(){
        return count == w[0] * h[0];
    }

    public static Shape rectangle(int width, int height){
        boolean[][] cells = new boolean[width][height];
        for(int x = 0; x < width; x++){
            for(int y = 0; y < height; y++){
                cells[x][y] = true;
            }
        }
        return new Shape(cells);
    }

    /**
     * Reads rows of text, top row first, as seen when the block faces right.
     * X or # is a tile of the block; a dot, dash or space is empty.
     */
    public static Shape parse(String block, String[] rows){
        int longest = 0;
        for(String row : rows){
            longest = Math.max(longest, row.length());
        }

        int minX = longest, maxX = -1, minY = rows.length, maxY = -1;
        for(int r = 0; r < rows.length; r++){
            for(int x = 0; x < rows[r].length(); x++){
                char c = rows[r].charAt(x);
                if(c == 'X' || c == 'x' || c == '#'){
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, r);
                    maxY = Math.max(maxY, r);
                }else if(c != '.' && c != '-' && c != ' '){
                    throw new IllegalArgumentException(block + ": shape may only use X for tiles and . for empty, found '" + c + "'");
                }
            }
        }
        if(maxX < 0) throw new IllegalArgumentException(block + ": shape has no X tiles");

        int width = maxX - minX + 1, height = maxY - minY + 1;
        if(width > Rects.maxSide || height > Rects.maxSide){
            throw new IllegalArgumentException(block + ": shape may be at most " + Rects.maxSide + " tiles wide and tall");
        }

        boolean[][] cells = new boolean[width][height];
        for(int x = 0; x < width; x++){
            for(int y = 0; y < height; y++){
                String row = rows[maxY - y];
                char c = minX + x < row.length() ? row.charAt(minX + x) : '.';
                cells[x][y] = c == 'X' || c == 'x' || c == '#';
            }
        }

        Shape shape = new Shape(cells);
        if(shape.connected() != shape.count){
            throw new IllegalArgumentException(block + ": all X tiles in a shape must touch by their sides");
        }
        return shape;
    }

    /** How many tiles can be reached from the anchor by stepping between sides. */
    private int connected(){
        boolean[][] seen = new boolean[w[0]][h[0]];
        return visit(seen, ax[0], ay[0]);
    }

    private int visit(boolean[][] seen, int x, int y){
        if(x < 0 || y < 0 || x >= w[0] || y >= h[0] || seen[x][y] || !filled[0][x][y]) return 0;
        seen[x][y] = true;
        return 1 + visit(seen, x + 1, y) + visit(seen, x - 1, y) + visit(seen, x, y + 1) + visit(seen, x, y - 1);
    }
}
