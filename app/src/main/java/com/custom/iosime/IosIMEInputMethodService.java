package com.custom.iosime;

import android.content.Intent;
import android.inputmethodservice.InputMethodService;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class IosIMEInputMethodService extends InputMethodService {

    private enum Mode {
        BOPOMOFO, ENGLISH, SYMBOLS, EMOJI
    }

    private Mode currentMode = Mode.BOPOMOFO;
    private boolean isPageB = false;
    private boolean isCandidateExpanded = false;

    private LinearLayout keyboardRowsContainer;
    private RecyclerView rvCandidates;
    private RecyclerView rvCandidatesExpanded;
    private TextView tvExpandCandidates;
    private CandidateAdapter candidateAdapter;
    private CandidateAdapter expandedCandidateAdapter;
    private BopomofoEngine engine;

    private final StringBuilder composingCode = new StringBuilder();
    private final List<String> candidatesList = new ArrayList<>();

    // 注音 A 頁
    private final String[] ROW_A1 = {"ㄅ", "ㄆ", "ㄇ", "ㄈ", "ㄉ", "ㄊ", "ㄋ", "ㄌ"};
    private final String[] ROW_A2 = {"ㄍ", "ㄎ", "ㄏ", "ㄐ", "ㄑ", "ㄒ", "ㄧ", "ㄨ", "ㄩ"};
    private final String[] ROW_A3 = {"PAGE_TOGGLE", "ㄓ", "ㄔ", "ㄕ", "ㄖ", "ㄗ", "ㄘ", "ㄙ", "BACKSPACE"};

    // 注音 B 頁
    private final String[] ROW_B1 = {"ㄚ", "ㄛ", "ㄜ", "ㄝ", "ㄞ", "ㄟ", "ㄠ", "ㄡ"};
    private final String[] ROW_B2 = {"ㄢ", "ㄣ", "ㄤ", "ㄥ", "ㄦ", "ㄧ", "ㄨ", "ㄩ"};
    private final String[] ROW_B3 = {"PAGE_TOGGLE", "ˊ", "ˇ", "ˋ", "˙", "BACKSPACE"};

    // 英文鍵盤
    private final String[] ROW_EN1 = {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"};
    private final String[] ROW_EN2 = {"a", "s", "d", "f", "g", "h", "j", "k", "l"};
    private final String[] ROW_EN3 = {"SHIFT", "z", "x", "c", "v", "b", "n", "m", "BACKSPACE"};

    // 123 數字/符號
    private final String[] ROW_NUM1 = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
    private final String[] ROW_NUM2 = {"-", "/", "：", "；", "（", "）", "$", "&", "@", "”"};
    private final String[] ROW_NUM3 = {"#+=", "。", "，", "、", "？", "！", "‘", "BACKSPACE"};

    // Emoji 列表
    private final String[] EMOJIS = {
        "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "😇",
        "🙂", "🙃", "😉", "😌", "😍", "🥰", "😘", "😗", "😙", "😚",
        "😋", "😛", "😝", "😜", "🤪", "🤨", "🧐", "🤓", "😎", "🤩",
        "🥳", "😏", "😒", "😞", "😔", "😟", "😕", "🙁", "😣", "😖",
        "👍", "👎", "👏", "🙌", "👐", "🤲", "🤝", "🙏", "❤️", "🔥"
    };

    @Override
    public View onCreateInputView() {
        View root = LayoutInflater.from(this).inflate(R.layout.keyboard_view, null);
        keyboardRowsContainer = root.findViewById(R.id.keyboard_rows_container);
        rvCandidates = root.findViewById(R.id.rv_candidates);
        rvCandidatesExpanded = root.findViewById(R.id.rv_candidates_expanded);
        tvExpandCandidates = root.findViewById(R.id.tv_expand_candidates);

        rvCandidates.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        candidateAdapter = new CandidateAdapter(candidatesList, this::onCandidateSelected);
        rvCandidates.setAdapter(candidateAdapter);

        rvCandidatesExpanded.setLayoutManager(new GridLayoutManager(this, 5));
        expandedCandidateAdapter = new CandidateAdapter(candidatesList, this::onCandidateSelected);
        rvCandidatesExpanded.setAdapter(expandedCandidateAdapter);

        tvExpandCandidates.setOnClickListener(v -> toggleCandidateExpansion());

        root.findViewById(R.id.btn_globe).setOnClickListener(v -> switchKeyboardMode());
        root.findViewById(R.id.btn_mic).setOnClickListener(v -> startVoiceRecognition());

        engine = new BopomofoEngine(this);
        renderKeyboard();
        return root;
    }

    private void toggleCandidateExpansion() {
        isCandidateExpanded = !isCandidateExpanded;
        rvCandidatesExpanded.setVisibility(isCandidateExpanded ? View.VISIBLE : View.GONE);
        keyboardRowsContainer.setVisibility(isCandidateExpanded ? View.GONE : View.VISIBLE);
        tvExpandCandidates.setText(isCandidateExpanded ? "∧" : "∨");
    }

    private void switchKeyboardMode() {
        if (currentMode == Mode.BOPOMOFO) {
            currentMode = Mode.ENGLISH;
        } else {
            currentMode = Mode.BOPOMOFO;
        }
        isPageB = false;
        if (isCandidateExpanded) toggleCandidateExpansion();
        renderKeyboard();
    }

    private void startVoiceRecognition() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "請說話...");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void renderKeyboard() {
        keyboardRowsContainer.removeAllViews();

        switch (currentMode) {
            case BOPOMOFO:
                if (!isPageB) {
                    addRow(ROW_A1, 48, false);
                    addRow(ROW_A2, 48, false);
                    addRow(ROW_A3, 48, false);
                } else {
                    addRow(ROW_B1, 48, false);
                    addRow(ROW_B2, 48, false);
                    addRow(ROW_B3, 48, true);
                }
                addBottomRow(48, "123", true);
                break;
            case ENGLISH:
                addRow(ROW_EN1, 48, false);
                addRow(ROW_EN2, 48, false);
                addRow(ROW_EN3, 48, false);
                addBottomRow(48, "123", false);
                break;
            case SYMBOLS:
                addRow(ROW_NUM1, 48, false);
                addRow(ROW_NUM2, 48, false);
                addRow(ROW_NUM3, 48, false);
                addBottomRow(48, "ㄅㄆㄇ", false);
                break;
            case EMOJI:
                renderEmojiView();
                break;
        }
    }

    private void renderEmojiView() {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(160)));
        RecyclerView rvEmoji = new RecyclerView(this);
        rvEmoji.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rvEmoji.setLayoutManager(new GridLayoutManager(this, 7));
        rvEmoji.setAdapter(new CandidateAdapter(Arrays.asList(EMOJIS), emoji -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.commitText(emoji, 1);
        }));
        row.addView(rvEmoji);
        keyboardRowsContainer.addView(row);
        addBottomRow(48, "ㄅㄆㄇ", false);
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
            float weight = 1.0f;
            if (isRowB3 && ("PAGE_TOGGLE".equals(key) || "BACKSPACE".equals(key))) {
                weight = 1.3f;
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
            lp.setMargins(dpToPx(2), 0, dpToPx(2), 0);
            btn.setLayoutParams(lp);
            btn.setTextSize(20);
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
            } else if ("SHIFT".equals(key)) {
                btn.setText("⇧");
                btn.setTextSize(18);
                btn.setBackgroundResource(R.drawable.key_bg_special);
            } else if ("#+=".equals(key)) {
                btn.setText("#+=");
                btn.setTextSize(16);
                btn.setBackgroundResource(R.drawable.key_bg_special);
            } else {
                btn.setText(key);
                btn.setBackgroundResource(R.drawable.key_bg_normal);
                btn.setOnClickListener(v -> handleSymbol(key));
            }
            row.addView(btn);
        }
        keyboardRowsContainer.addView(row);
    }

    private void addBottomRow(int heightDp, String modeSwitchText, boolean isZh) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(heightDp)
        ));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dpToPx(3), 0, dpToPx(3));

        Button btn123 = createBottomKey(modeSwitchText, 1.3f, true);
        btn123.setOnClickListener(v -> {
            if ("123".equals(modeSwitchText)) {
                currentMode = Mode.SYMBOLS;
            } else {
                currentMode = Mode.BOPOMOFO;
            }
            renderKeyboard();
        });

        Button btnEmoji = createBottomKey(currentMode == Mode.EMOJI ? "ABC" : "😊", 1.0f, true);
        btnEmoji.setOnClickListener(v -> {
            currentMode = (currentMode == Mode.EMOJI) ? Mode.BOPOMOFO : Mode.EMOJI;
            renderKeyboard();
        });

        String spaceText = isZh ? (composingCode.length() > 0 ? "注" : "空白") : "space";
        Button btnSpace = createBottomKey(spaceText, 4.3f, false);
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
        if (currentMode != Mode.BOPOMOFO) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.commitText(symbol, 1);
            return;
        }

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
        expandedCandidateAdapter.notifyDataSetChanged();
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
        expandedCandidateAdapter.notifyDataSetChanged();

        if (isCandidateExpanded) toggleCandidateExpansion();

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
