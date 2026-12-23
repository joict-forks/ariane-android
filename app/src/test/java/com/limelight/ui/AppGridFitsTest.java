package com.limelight.ui;

import static org.junit.Assert.assertTrue;

import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.GridView;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w960dp-h540dp-land-mdpi")
public class AppGridFitsTest {
    private static final int TILE_DP = 128;

    @Test
    public void everyColumnStaysInsideTheGrid() {
        ContextThemeWrapper context = new ContextThemeWrapper(
                ApplicationProvider.getApplicationContext(), android.R.style.Theme_Material);

        // 882dp is the width left on a 1080p TV, the rest are phones and tablets
        for (int width : new int[]{280, 312, 552, 752, 868, 882, 912, 1232}) {
            GridView grid = (GridView) LayoutInflater.from(context).inflate(R.layout.app_grid_view, null);
            grid.setAdapter(new ArrayAdapter<String>(context, 0, new String[24]) {
                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    View tile = new View(context);
                    tile.setLayoutParams(new GridView.LayoutParams(TILE_DP, 215));
                    return tile;
                }
            });
            grid.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY));
            grid.layout(0, 0, width, 400);

            assertTrue(grid.getChildCount() > 0);
            for (int i = 0; i < grid.getChildCount(); i++) {
                View tile = grid.getChildAt(i);
                assertTrue("tile " + i + " spans " + tile.getLeft() + ".." + tile.getRight() + " in " + width,
                        tile.getLeft() >= 0 && tile.getRight() <= width);
            }
        }
    }
}
