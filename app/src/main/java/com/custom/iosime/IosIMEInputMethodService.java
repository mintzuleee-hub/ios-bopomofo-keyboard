package com.custom.iosime;

import android.inputmethodservice.InputMethodService;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public class IosIMEInputMethodService extends InputMethodService {

    private LinearLayout keyboardRowsContainer;
    private RecyclerView rvCandidates;
    private CandidateAdapter candidateAdapter;
    private BopomofoEngine engine;

    private boolean isPageB = false;
    private final StringBuilder composingCode = new StringBuilder();
    private final List<String> candidatesList = new ArrayList<>();

    private final String[] ROW_A1 = {"ㄅ", "ㄆ", "ㄇ", "ㄈ", "ㄉ", "ㄊ", "ㄋ", "ㄌ"};
    private final String[] ROW_A2 = {"ㄍ", "ㄎ", "ㄏ", "ㄐ", "ㄑ", "ㄒ", "ㄧ", "ㄨ", "ㄩ"};
    private final String[] ROW_A3 = {"PAGE_TOGGLE", "ㄓ", "ㄔ", "ㄕ", "ㄖ", "ㄗ", "ㄘ", "ㄙ", "BACKSPACE"};

    private final String[] ROW_B1 = {"ㄚ", "ㄛ", "ㄜ", "ㄝ", "ㄞ", "ㄟ", "ㄠ", "ㄡ"};
    private final String[] ROW_B2 = {"ㄢ", "ㄣ", "ㄤ", "ㄥ", "ㄦ", "ㄧ", "ㄨ", "ㄩ"};
    private final String[] ROW_B3 = {"PAGE_TOGGLE", "ˊ", "ˇ", "ˋ", "˙", "BACKSPACE"};

    @Override
    public View onCreateInputView() {
        View root = LayoutInflater.from(this).inflate(R.layout.keyboard_view, null);
        keyboardRowsContainer = root.findViewById(R.id.keyboard_rows_container);
        rvCandidates = root.findViewById(R.id.rv_candidates);

        rvCandidates.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        candidateAdapter = new CandidateAdapter(candidatesList, this::onCandidateSelected);
        rvCandidates.setAdapter(candidateAdapter);

        engine = new BopomofoEngine(this);
        renderKeyboard();
        return root;
    }

    private void renderKeyboard() {
        keyboardRowsContainer.removeAllViews();

        if (!isPageB) {
            addRow(ROW_A1, 50, false);
            addRow(ROW_A2, 50, false);
            addRow(ROW_A3, 50, false);
        } else {
            addRow(ROW_B1, 50, false);
            addRow(ROW_B2, 50, false);
            addRow(ROW_B3, 50, true);
        }
        addBottomRow(50);
    }

    private void addRow(String[] keys, int heightDp, boolean isRowB3) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(heightDp)
        ));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dpToPx(3), 0, dpToPx(3));

        for (String key : keys) {
            Button btn = new Button(this);
            float weight = (isRowB3 && ("PAGE_TOGGLE".equals(key) || "BACKSPACE".equals(key))) ? 1.3f : 1.0f;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
            lp.setMargins(dpToPx(2), 0, dpToPx(2), 0);
            btn.setLayoutParams(lp);
            btn.setTextSize(21);
            btn.setTextColor(getColor(R.color.ios_text_color));
            btn.setPadding(0, 0, 0, 0);

            if ("PAGE_TOGGLE".equals(key)) {
                btn.setText(isPageB ? "⬆" : "⇧");
                btn.setTextSize(18);
                btn.setBackgroundResource(R.drawable.key_bg_special);
                btn.setOnClickListener(v -> {
                    isPageB = !isPageB;
                    renderKeyboard();
                });
            } else if ("BACKSPACE".equals(key)) {
                btn.setText("⌫");
                btn.setTextSize(18);
                btn.setBackgroundResource(R.drawable.key_bg_special);
                btn.setOnClickListener(v -> handleBackspace());
            } else {
                btn.setText(key);
                btn.setBackgroundResource(R.drawable.key_bg_normal);
                btn.setOnClickListener(v -> handleSymbol(key));
            }
            row.addView(btn);
        }
        keyboardRowsContainer.addView(row);
    }

    private void addBottomRow(int heightDp) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(heightDp)
        ));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dpToPx(3), 0, dpToPx(3));

        Button btn123 = createBottomKey("123", 1.2f, true);
        Button btnEmoji = createBottomKey("😊", 1.0f, true);

        String spaceText = composingCode.length() > 0 ? "注" : "空白";
        Button btnSpace = createBottomKey(spaceText, 4.5f, false);
        btnSpace.setOnClickListener(v -> handleSpace());

        Button btnEnter = createBottomKey("⏎", 1.4f, true);
        btnEnter.setOnClickListener(v -> {
            if (composingCode.length() > 0) {
                commitComposingText(composingCode.toString());
            } else {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) ic.sendKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER));
            }
        });

        row.addView(btn123);
        row.addView(btnEmoji);
        row.addView(btnSpace);
        row.addView(btnEnter);

        keyboardRowsContainer.addView(row);
    }

    private Button createBottomKey(String text, float weight, boolean special) {
        Button btn = new Button(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dpToPx(2), 0, dpToPx(2), 0);
        btn.setLayoutParams(lp);
        btn.setText(text);
        btn.setTextSize(16);
        btn.setTextColor(getColor(R.color.ios_text_color));
        btn.setBackgroundResource(special ? R.drawable.key_bg_special : R.drawable.key_bg_normal);
        return btn;
    }

    private void handleSymbol(String symbol) {
        composingCode.append(symbol);

        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.setComposingText(composingCode.toString(), 1);
        }

        boolean isTone = symbol.matches("[ˊˇˋ˙]");

        if (!isPageB && !isTone) {
            isPageB = true;
            renderKeyboard();
        } else if (isTone) {
            isPageB = false;
            renderKeyboard();
        }
        updateCandidates();
    }

    private void handleSpace() {
        if (composingCode.length() > 0) {
            updateCandidates();
            if (!candidatesList.isEmpty()) {
                onCandidateSelected(candidatesList.get(0));
            } else {
                commitComposingText(composingCode.toString());
            }
        } else {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.commitText(" ", 1);
        }
    }

    private void handleBackspace() {
        if (composingCode.length() > 0) {
            composingCode.deleteCharAt(composingCode.length() - 1);
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                if (composingCode.length() > 0) {
                    ic.setComposingText(composingCode.toString(), 1);
                } else {
                    ic.finishComposingText();
                }
            }
            if (composingCode.length() == 0) {
                isPageB = false;
                renderKeyboard();
            }
            updateCandidates();
        } else {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.deleteSurroundingText(1, 0);
        }
    }

    private void updateCandidates() {
        candidatesList.clear();
        if (composingCode.length() > 0) {
            candidatesList.addAll(engine.getCandidates(composingCode.toString()));
        }
        candidateAdapter.notifyDataSetChanged();
    }

    private void commitComposingText(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.finishComposingText();
            ic.commitText(text, 1);
        }
        composingCode.setLength(0);
        candidatesList.clear();
        candidateAdapter.notifyDataSetChanged();

        if (isPageB) {
            isPageB = false;
            renderKeyboard();
        }
    }

    private void onCandidateSelected(String text) {
        commitComposingText(text);
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }

    private static class CandidateAdapter extends RecyclerView.Adapter<CandidateAdapter.ViewHolder> {
        private final List<String> list;
        private final OnItemClick listener;

        interface OnItemClick {
            void onClick(String text);
        }

        CandidateAdapter(List<String> list, OnItemClick listener) {
            this.list = list;
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_candidate, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            String text = list.get(position);
            holder.tv.setText(text);
            holder.itemView.setOnClickListener(v -> listener.onClick(text));
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView tv;
            ViewHolder(View itemView) {
                super(itemView);
                tv = itemView.findViewById(R.id.tv_candidate);
            }
        }
    }
}
