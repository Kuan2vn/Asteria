package com.limelight.grid;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.content.Context;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.TextView;

import com.limelight.look.Block;
import com.limelight.look.Look;
import com.limelight.look.Page;
import com.limelight.look.Palette;
import com.limelight.PcView;
import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.preferences.PreferenceConfiguration;

import java.util.Collections;
import java.util.Comparator;

public class PcGridAdapter extends GenericGridAdapter<PcView.ComputerObject> {
    public interface OnMore {
        void accept(PcView.ComputerObject computer);
    }

    /** The button with the dots, for everybody who does not think of holding the card. */
    public OnMore onMore;

    public PcGridAdapter(Context context, PreferenceConfiguration prefs) {
        super(context, getLayoutIdForPreferences(prefs));
    }

    private static int getLayoutIdForPreferences(PreferenceConfiguration prefs) {
        return R.layout.pc_grid_item;
    }

    public void updateLayoutWithPreferences(Context context, PreferenceConfiguration prefs) {
        // This will trigger the view to reload with the new layout
        setLayoutId(getLayoutIdForPreferences(prefs));
    }

    public void addComputer(PcView.ComputerObject computer) {
        itemList.add(computer);
        sortList();
    }

    private void sortList() {
        Collections.sort(itemList, new Comparator<PcView.ComputerObject>() {
            @Override
            public int compare(PcView.ComputerObject lhs, PcView.ComputerObject rhs) {
                return lhs.details.name.toLowerCase().compareTo(rhs.details.name.toLowerCase());
            }
        });
    }

    public boolean removeComputer(PcView.ComputerObject computer) {
        return itemList.remove(computer);
    }

    @Override
    public void populateView(View parentView, ImageView imgView, RelativeLayout gridMask, ProgressBar prgView, TextView txtView, ImageView overlayView, PcView.ComputerObject obj) {
        ComputerDetails details = obj.details;
        boolean online = details.state == ComputerDetails.State.ONLINE;
        boolean paired = details.pairState != PairingManager.PairState.NOT_PAIRED;
        float dp = context.getResources().getDisplayMetrics().density;
        Palette look = Look.now;

        View card = parentView.findViewById(R.id.pc_card);
        if (card.getBackground() == null) Page.card(card, false);
        imgView.setImageResource(R.drawable.ic_computer);
        imgView.setImageTintList(ColorStateList.valueOf(online ? look.onFill : look.hint));
        imgView.setBackground(Block.round(online ? look.fill : look.raised, 16 * dp));
        prgView.setVisibility(details.state == ComputerDetails.State.UNKNOWN ? View.VISIBLE : View.INVISIBLE);
        prgView.setIndeterminateTintList(ColorStateList.valueOf(look.accent));
        txtView.setText(details.name);
        txtView.setTextColor(look.text);

        int status;
        if (details.state == ComputerDetails.State.UNKNOWN) status = R.string.home_pc_checking;
        else if (!online) status = R.string.home_pc_offline;
        else if (!paired) status = R.string.home_pc_unpaired;
        else if (details.runningGameId != 0) status = R.string.home_pc_running;
        else status = R.string.home_pc_ready;
        TextView statusView = parentView.findViewById(R.id.pc_status);
        statusView.setText(status);
        statusView.setTextColor(look.text2);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(online && paired ? look.light ? 0xFF1C9A5B : 0xFF56D798 : online ? look.accent : look.hint);
        dot.setBounds(0, 0, Math.round(8 * dp), Math.round(8 * dp));
        statusView.setCompoundDrawablesRelative(dot, null, null, null);

        // Exactly online and unpaired, so that it never meets the spinner
        overlayView.setVisibility(online && !paired ? View.VISIBLE : View.GONE);
        overlayView.setImageResource(R.drawable.ic_lock);
        overlayView.setImageTintList(ColorStateList.valueOf(look.text));
        overlayView.setBackground(Block.round(look.card, 11 * dp));

        ImageView more = parentView.findViewById(R.id.pc_more);
        Page.icons(more);
        more.setOnClickListener(view -> onMore.accept(obj));
    }
}
