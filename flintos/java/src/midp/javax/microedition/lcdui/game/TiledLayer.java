package javax.microedition.lcdui.game;

import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.Graphics;

public class TiledLayer extends Layer {
    private int cellHeight;
    private int cellWidth;
    private int rows;
    private int columns;
    private int[][] cellMatrix;

    Image sourceImage;
    private int numberOfTiles;
    private int tileCols;

    private int[] anim_to_static;
    private int numOfAnimTiles;

    public TiledLayer(int columns, int rows, Image image, int tileWidth, int tileHeight) {
        super(columns < 1 || tileWidth < 1 ? -1 : columns * tileWidth, rows < 1 || tileHeight < 1 ? -1 : rows * tileHeight);

        if (((image.getWidth() % tileWidth) != 0) || ((image.getHeight() % tileHeight) != 0))
            throw new IllegalArgumentException();

        this.columns = columns;
        this.rows = rows;

        cellMatrix = new int[rows][columns];

        int noOfFrames = (image.getWidth() / tileWidth) * (image.getHeight() / tileHeight);
        createStaticSet(image,  noOfFrames + 1, tileWidth, tileHeight, true);
    }

    public int createAnimatedTile(int staticTileIndex) {
        if (staticTileIndex < 0 || staticTileIndex >= numberOfTiles)
            throw new IndexOutOfBoundsException();

        if (anim_to_static == null) {
            anim_to_static = new int[4];
            numOfAnimTiles = 1;
        }
        else if (numOfAnimTiles == anim_to_static.length) {
            int new_anim_tbl[] = new int[anim_to_static.length * 2];
            System.arraycopy(anim_to_static, 0, new_anim_tbl, 0, anim_to_static.length);
            anim_to_static = new_anim_tbl;
        }
        anim_to_static[numOfAnimTiles] = staticTileIndex;
        numOfAnimTiles++;
        return (-(numOfAnimTiles - 1));
    }

    public void setAnimatedTile(int animatedTileIndex, int staticTileIndex) {
        if (staticTileIndex < 0 || staticTileIndex >= numberOfTiles)
            throw new IndexOutOfBoundsException();

        animatedTileIndex = - animatedTileIndex;
        if (anim_to_static == null || animatedTileIndex <= 0 || animatedTileIndex >= numOfAnimTiles)
            throw new IndexOutOfBoundsException();

        anim_to_static[animatedTileIndex] = staticTileIndex;
    }

    public int getAnimatedTile(int animatedTileIndex) {
        animatedTileIndex = - animatedTileIndex;
        if (anim_to_static == null || animatedTileIndex <= 0 || animatedTileIndex >= numOfAnimTiles)
            throw new IndexOutOfBoundsException();

        return anim_to_static[animatedTileIndex];
    }

    public void setCell(int col, int row, int tileIndex) {
        if (col < 0 || col >= this.columns || row < 0 || row >= this.rows)
            throw new IndexOutOfBoundsException();

        if (tileIndex > 0) {
            if (tileIndex >= numberOfTiles)
                throw new IndexOutOfBoundsException();
        }
        else if (tileIndex < 0) {
            if (anim_to_static == null || (-tileIndex) >= numOfAnimTiles)
                throw new IndexOutOfBoundsException();
        }

        cellMatrix[row][col] = tileIndex;
    }

    public int getCell(int col, int row) {
        if (col < 0 || col >= this.columns || row < 0 || row >= this.rows)
            throw new IndexOutOfBoundsException();
        return cellMatrix[row][col];
    }

    public void fillCells(int col, int row, int numCols, int numRows, int tileIndex) {
        if (numCols < 0 || numRows < 0)
            throw new IllegalArgumentException();

        if (col < 0 || col >= this.columns || row < 0 || row >= this.rows || col + numCols > this.columns || row + numRows > this.rows)
            throw new IndexOutOfBoundsException();

        if (tileIndex > 0) {
            if (tileIndex >= numberOfTiles)
                throw new IndexOutOfBoundsException();
        }
        else if (tileIndex < 0) {
            if (anim_to_static == null || (-tileIndex) >= numOfAnimTiles)
                throw new IndexOutOfBoundsException();
        }

        for (int rowCount = row; rowCount < row + numRows; rowCount++) {
            for (int columnCount = col; columnCount < col + numCols; columnCount++)
                cellMatrix[rowCount][columnCount] = tileIndex;
        }
    }

    public final int getCellWidth() {
        return cellWidth;
    }

    public final int getCellHeight() {
        return cellHeight;
    }

    public final int getColumns() {
        return columns;
    }

    public final int getRows() {
        return rows;
    }

    public void setStaticTileSet(Image image, int tileWidth, int tileHeight) {
        if (tileWidth < 1 || tileHeight < 1 || ((image.getWidth() % tileWidth) != 0) || ((image.getHeight() % tileHeight) != 0))
             throw new IllegalArgumentException();
        setWidthImpl(columns * tileWidth);
        setHeightImpl(rows * tileHeight);

        int noOfFrames = (image.getWidth() / tileWidth) * (image.getHeight() / tileHeight);
        if (noOfFrames >= (numberOfTiles - 1))
            createStaticSet(image, noOfFrames + 1, tileWidth, tileHeight, true);
        else
            createStaticSet(image, noOfFrames + 1, tileWidth, tileHeight, false);
    }

    public final void paint(Graphics g) {
        if (g == null)
            throw new NullPointerException();

        if (visible) {
            int cellW = this.cellWidth;
            int cellH = this.cellHeight;
            int startColumn = 0;
            int endColumn = this.columns;
            int startRow = 0;
            int endRow = this.rows;

            int clipX = g.getClipX();
            int clipY = g.getClipY();

            int number = (clipX - this.x) / cellW;
            if (number > 0)
                startColumn = number;

            int endX = this.x + (this.columns * cellW);
            int endClipX = clipX + g.getClipWidth();
            number = (endX - endClipX) / cellW;
            if (number > 0)
                endColumn -= number;

            number = (clipY - this.y) / cellH;
            if (number > 0)
                startRow = number;

            int endY = this.y + (this.rows * cellH);
            int endClipY = clipY + g.getClipHeight();
            number = (endY - endClipY) / cellH;
            if (number > 0)
                endRow -= number;

            Image src = this.sourceImage;
            int tCols = this.tileCols;
            int startX = this.x + (startColumn * cellW);
            int ty = this.y + (startRow * cellH);
            for (int row = startRow; row < endRow; row++, ty += cellH) {
                int[] rowCells = cellMatrix[row];
                int tx = startX;
                for (int column = startColumn; column < endColumn; column++, tx += cellW) {
                    int tileIndex = rowCells[column];
                    if (tileIndex == 0)
                        continue;
                    if (tileIndex < 0) {
                        tileIndex = anim_to_static[-tileIndex];
                        if (tileIndex == 0)
                            continue;
                    }
                    int idx = tileIndex - 1;
                    int sx = (idx % tCols) * cellW;
                    int sy = (idx / tCols) * cellH;
                    g.drawRegion(src, sx, sy, cellW, cellH, Sprite.TRANS_NONE, tx, ty, Graphics.TOP | Graphics.LEFT);
                }
            }
        }
    }

    private void createStaticSet(Image image, int noOfFrames, int tileWidth, int tileHeight, boolean maintainIndices) {
        cellWidth = tileWidth;
        cellHeight = tileHeight;

        sourceImage = image;

        numberOfTiles = noOfFrames;
        tileCols = image.getWidth() / tileWidth;

        if (!maintainIndices) {
            for (rows = 0; rows < cellMatrix.length; rows++) {
                int totalCols = cellMatrix[rows].length;
                for (columns = 0; columns < totalCols; columns++)
                    cellMatrix[rows][columns] = 0;
            }
            anim_to_static = null;
        }
    }
}
