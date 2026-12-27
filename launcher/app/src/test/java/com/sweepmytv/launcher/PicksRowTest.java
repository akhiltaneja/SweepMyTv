package com.sweepmytv.launcher;

import static org.junit.Assert.*;
import android.app.Activity;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.view.ViewGroup;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=29, qualifiers="w960dp-h540dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PicksRowTest {
    @Test public void rapidTapsCannotQueueSeveralRevolutionsBehindFocus() {
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        PicksRow row = new PicksRow(activity, null);
        List<View> views = new ArrayList<>();
        for (int i = 0; i < 12; i++) views.add(new View(activity));
        row.setItems(views, 3, 0);
        int slot = PicksRow.SMALL_W + PicksRow.GAP;
        for (int direction : new int[]{1, -1}) {
            for (int i = 0; i < 40; i++) {
                int next = Math.floorMod(row.anchor() + direction, 3);
                row.setAnchor(next, true, direction);
                assertEquals(next, row.anchor());
                assertTrue(Math.abs(row.camera().target - row.camera().value) <= slot);
            }
            for (int frame = 0; frame < 45; frame++) row.advance(1f / 60);
            assertTrue(row.camera().settled());
        }
    }

    @Test public void longShelfReusesSlotsAcrossWrapReversalAndTabJumps() {
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        PicksRow row = new PicksRow(activity, null);
        int capacity = PicksRow.windowSize(960, PicksRow.SMALL_W);
        int titles = 113;
        row.setWindowedItems(titles, 112, capacity, index -> {
            View view = new View(activity);
            view.setTag(index);
            return view;
        }, View::setTag);
        int width = activity.getResources().getDisplayMetrics().widthPixels;
        row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        row.layout(0, 0, width, row.getMeasuredHeight());
        List<View> original = new ArrayList<>();
        for (int i = 0; i < capacity; i++) original.add(row.getChildAt(i));
        int anchor = 112;
        for (int i = 0; i < titles * 2; i++) {
            int direction = i % 9 < 6 ? 1 : -1;
            anchor = Math.floorMod(anchor + direction, titles);
            row.setAnchor(anchor, true, direction);
            assertEquals(anchor, row.anchorItem().getTag());
            for (int frame = 0; frame < 3; frame++) row.advance(1f / 60);
            assertFilled(row, activity.getResources().getDisplayMetrics().density);
        }
        for (int jump : new int[]{61, 112, 0}) {
            row.setAnchor(jump, false);
            assertEquals(jump, row.anchorItem().getTag());
            for (int i = 0; i < capacity; i++) {
                assertSame(original.get(i), row.getChildAt(i));
                assertEquals(row.titleAtSlot(i), row.getChildAt(i).getTag());
            }
        }
        assertEquals(capacity, row.getChildCount());
    }

    @Test public void shortAndFullReelsHaveNoBlankTailBeforeOrDuringEitherBoundary() {
        for (int titles : new int[]{2,3,12}) for (boolean expanded : new boolean[]{false,true}) {
            var controller=Robolectric.buildActivity(Activity.class).setup();
            Activity activity=controller.get();
            PicksRow row=new PicksRow(activity,null);
            if (!expanded) row.fixedCards(140,210);
            int small=expanded ? PicksRow.SMALL_W : 140;
            List<View> views=new ArrayList<>();
            int count=PicksRow.viewCount(titles,960,small,PicksRow.GAP);
            for(int i=0;i<count;i++){View v=new View(activity);v.setTag(i%titles);views.add(v);}
            row.setItems(views,titles,0);
            FrameLayout parent=new FrameLayout(activity);
            parent.addView(row,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
            activity.setContentView(parent);
            float dp=activity.getResources().getDisplayMetrics().density;
            row.measure(View.MeasureSpec.makeMeasureSpec(Math.round(960*dp),View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(Math.round(210*dp),View.MeasureSpec.EXACTLY));
            row.layout(0,0,Math.round(960*dp),Math.round(210*dp));
            for(int direction : new int[]{1,-1}) for(int move=0;move<titles*3+2;move++) {
                assertFilled(row,dp);
                int next=Math.floorMod(row.anchor()+direction,titles);
                float oldTarget=row.camera().target;
                row.setAnchor(next,true,direction);
                assertTrue("Camera must continue in the pressed direction",direction*(row.camera().target-oldTarget)>0);
                for(int frame=0;frame<32;frame++) {
                    row.advance(1f/60);
                    assertFilled(row,dp);
                    if (expanded) for (View view : views) {
                        assertEquals("Cards retain the 2:3 portrait width", Math.round(PicksRow.CARD_H * 2f / 3 * dp), view.getWidth());
                    }
                }
                assertEquals(next,row.anchor());assertEquals(next,row.anchorItem().getTag());
                assertEquals("Selected title remains aligned after recycling",Math.round(40*dp),row.anchorItem().getLeft(),2);
                assertEquals("Views never accumulate",count,row.getChildCount());
                for(int i=0;i<count;i++)assertSame(views.get(i),row.getChildAt(i));
            }
            controller.pause().stop().destroy();
        }
    }

    @Test public void fastDirectionChangesKeepPortraitGeometryAndTheReelFilled() {
        var controller=Robolectric.buildActivity(Activity.class).setup();Activity activity=controller.get();
        PicksRow row=new PicksRow(activity,null);List<View> views=new ArrayList<>();
        FrameLayout parent=new FrameLayout(activity);
        parent.addView(row,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.setContentView(parent);
        for(int i=0;i<12;i++)views.add(new View(activity));
        row.setItems(views,3,0);
        float dp=activity.getResources().getDisplayMetrics().density;
        row.measure(View.MeasureSpec.makeMeasureSpec(Math.round(960*dp),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.round(186*dp),View.MeasureSpec.EXACTLY));
        row.layout(0,0,Math.round(960*dp),Math.round(186*dp));
        for(int i=0;i<60;i++) {
            int direction=i%7<5?1:-1;
            row.setAnchor(Math.floorMod(row.anchor()+direction,3),true,direction);
            for(int frame=0;frame<3;frame++)row.advance(1f/60);
            assertFilled(row,dp);
        }
        controller.pause().stop().destroy();
    }

    @Test public void shortNonLoopingShelfShowsEachTitleOnceAndKeepsBothVisible() {
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        PicksRow row = new PicksRow(activity, null);
        View first = new View(activity), second = new View(activity);
        float density = activity.getResources().getDisplayMetrics().density;
        assertFalse(PicksRow.canLoopWithoutRepeats(2, 960, 140));
        assertTrue(PicksRow.canLoopWithoutRepeats(12, 960, 140));
        row.fixedCards(140, 210);
        row.setLooping(false);
        row.setItems(List.of(first, second), 2, 0);
        int width = Math.round(960 * density), height = Math.round(210 * density);
        row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        row.layout(0, 0, width, height);

        row.setAnchor(0, false);
        assertFalse("Entering a settled shelf preserves its layout", row.isLayoutRequested());
        int firstX = first.getLeft(), secondX = second.getLeft();
        row.setAnchor(1, false, 1);
        row.setAnchor(2, false, 1);
        assertSame(second, row.anchorItem());
        assertEquals(firstX, first.getLeft());
        assertEquals(secondX, second.getLeft());
        assertTrue(firstX >= 0 && second.getRight() <= width);
        assertEquals(2, row.getChildCount());
        row.setAnchor(-1, false, -1);
        assertSame(first, row.anchorItem());
    }

    @Test public void oneScreenMinimumTracksThePosterWidthAndViewport() {
        assertEquals(6, PicksRow.minimumTitlesToFill(960, 140));
        assertEquals(4, PicksRow.minimumTitlesToFill(640, 140));
        assertEquals(8, PicksRow.minimumTitlesToFill(1280, 140));
    }

    private static void assertFilled(PicksRow row,float dp) {
        List<View> ordered=new ArrayList<>();
        for(int i=0;i<row.getChildCount();i++)ordered.add(row.getChildAt(i));
        ordered.sort(Comparator.comparingInt(View::getLeft));
        int edge=Math.round(40*dp),limit=Math.round(960*dp),gap=Math.round(PicksRow.GAP*dp);
        for(View child:ordered) {
            if(child.getRight()<edge)continue;
            assertTrue("Blank tail or recycling hole at "+edge+" before "+child.getLeft(),child.getLeft()<=edge+gap+2);
            edge=Math.max(edge,child.getRight());if(edge>=limit)return;
        }
        fail("Reel ended before viewport edge: "+edge+" < "+limit);
    }
}
