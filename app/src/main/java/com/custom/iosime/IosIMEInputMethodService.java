package com.custom.iosime;

import android.content.Intent;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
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
        BOPOMOFO, ENGLISH, SYMBOLS_1, SYMBOLS_2, EMOJI
    }

    private Mode currentMode = Mode.BOPOMOFO;
    private boolean isPageB = false;
    private boolean isCandidateExpanded = false;
    private boolean isShift = false;

    private LinearLayout keyboardRowsContainer;
    private RecyclerView rvCandidates;
    private RecyclerView rvCandidatesExpanded;
    private TextView tvExpandCandidates;
    private CandidateAdapter candidateAdapter;
    private CandidateAdapter expandedCandidateAdapter;
    private BopomofoEngine engine;

    private final StringBuilder composingCode = new StringBuilder();
    private final List<BopomofoEngine.CandidateItem> candidatesList = new ArrayList<>();

    // 長按加速刪除控制
    private final Handler deleteHandler = new Handler(Looper.getMainLooper());
    private int deleteInterval = 100;
    private final Runnable deleteRunnable = new Runnable() {
        @Override
        public void run() {
            handleBackspace();
            deleteInterval = Math.max(30, deleteInterval - 8);
            deleteHandler.postDelayed(this, deleteInterval);
        }
    };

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

    // 123 符號第一頁 (注音模式為全形，英文模式為半形)
    private final String[] ROW_NUM1 = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
    private final String[] ROW_NUM2_ZH = {"-", "/", "：", "；", "（", "）", "$", "&", "@", "”"};
    private final String[] ROW_NUM3_ZH = {"#+=", "。", "，", "、", "？", "！", "‘", "BACKSPACE"};

    private final String[] ROW_NUM2_EN = {"-", "/", ":", ";", "(", ")", "$", "&", "@", "\""};
    private final String[] ROW_NUM3_EN = {"#+=", ".", ",", "?", "!", "'", "BACKSPACE"};

    // #+= 符號第二頁
    private final String[] ROW_SYM1 = {"[", "]", "{", "}", "#", "%", "^", "*", "+", "="};
    private final String[] ROW_SYM2 = {"_", "\\", "|", "~", "<", ">", "$", "•", "`", "§"};
    private final String[] ROW_SYM3 = {"123", "...", ",", "?", "!", "'", "BACKSPACE"};

    // 大量 Emoji 列表 (120+ 常用表情與符號)
    private final String[] EMOJIS = {
        "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "😊", "😇",
        "🙂", "🙃", "😉", "😌", "😍", "🥰", "😘", "😗", "😙", "😚",
        "😋", "😛", "😝", "😜", "🤪", "🤨", "🧐", "🤓", "😎", "🤩",
        "🥳", "😏", "😒", "😞", "😔", "😟", "😕", "🙁", "😣", "😖",
        "😫", "😩", "🥺", "😢", "😭", "😤", "😠", "😡", "🤬", "🤯",
        "😳", "🥵", "🥶", "😱", "😨", "😰", "😥", "😓", "🤗", "🤔",
        "🤭", "🤫", "🤥", "😶", "😐", "😑", "😬", "🙄", "😯", "😦",
        "👍", "👎", "👊", "✊", "🤛", "🤜", "🤞", "✌️", "🤟", "🤘",
        "👌", "🤏", "👈", "👉", "👆", "👇", "☝️", "✋", "🤚", "🖐",
        "🖖", "👋", "🤙", "💪", "🙏", "👏", "🙌", "👐", "🤲", "🤝",
        "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔",
        "❣️", "💕", "💞", "💓", "💗", "💖", "💘", "💝", "🔥", "✨",
        "🎉", "🎊", "💯", "🎈", "🎂", "🎁", "📱", "💻", "💡", "💰"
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
        clearComposing();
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
        } catch (Exception e) {}
    }

    private void renderKeyboard() {
        keyboardRowsContainer.removeAllViews();

        switch (currentMode) {
            case BOPOMOFO:
                if (!isPageB) {
                    addRow(ROW_A1, 46, false);
                    addRow(ROW_A2, 46, false);
                    addRow(ROW_A3, 46, false);
                } else {
                    addRow(ROW_B1, 46, false);
                    addRow(ROW_B2, 46, false);
                    addRow(ROW_B3, 46, true);
                }
                addBottomRow(46, "123", true);
                break;
            case ENGLISH:
                addRow(ROW_EN1, 46, false);
                addRow(ROW_EN2, 46, false);
                addRow(ROW_EN3, 46, false);
                addBottomRow(46, "123", false);
                break;
            case SYMBOLS_1:
                addRow(ROW_NUM1, 46, false);
                addRow(isPageB ? ROW_NUM2_EN : ROW_NUM2_ZH, 46, false);
                addRow(isPageB ? ROW_NUM3_EN : ROW_NUM3_ZH, 46, false);
                addBottomRow(46, "ㄅㄆㄇ", false);
                break;
            case SYMBOLS_2:
                addRow(ROW_SYM1, 46, false);
                addRow(ROW_SYM2, 46, false);
                addRow(ROW_SYM3, 46, false);
                addBottomRow(46, "ㄅㄆㄇ", false);
                break;
            case EMOJI:
                renderEmojiView();
                break;
        }
    }

    private void renderEmojiView() {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(140)));
        RecyclerView rvEmoji = new RecyclerView(this);
        rvEmoji.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rvEmoji.setLayoutManager(new GridLayoutManager(this, 8));

        List<BopomofoEngine.CandidateItem> emojiItems = new ArrayList<>();
        for (String e : EMOJIS) {
            emojiItems.add(new BopomofoEngine.CandidateItem(e, 0));
        }

        rvEmoji.setAdapter(new CandidateAdapter(emojiItems, item -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.commitText(item.text, 1);
        }));
        row.addView(rvEmoji);
        keyboardRowsContainer.addView(row);
        addBottomRow(46, "ㄅㄆㄇ", false);
    }

    private void addRow(String[] keys, int heightDp, boolean isRowB3) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(heightDp)
        ));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dpToPx(2), 0, dpToPx(2));

        for (String key : keys) {
            Button btn = new Button(this);
            float weight = (isRowB3 && ("PAGE_TOGGLE".equals(key) || "BACKSPACE".equals(key))) ? 1.3f : 1.0f;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
            lp.setMargins(dpToPx(2), 0, dpToPx(2), 0);
            btn.setLayoutParams(lp);
            btn.setTextSize(19);
            btn.setTextColor(getColor(R.color.ios_text_color));
            btn.setPadding(0, 0, 0, 0);

            if ("PAGE_TOGGLE".equals(key)) {
                btn.setText(isPageB ? "⬆" : "⇧");
                btn.setTextSize(17);
                btn.setBackgroundResource(R.drawable.key_bg_special);
                btn.setOnClickListener(v -> {
                    isPageB = !isPageB;
                    renderKeyboard();
                });
            } else if ("BACKSPACE".equals(key)) {
                btn.setText("⌫");
                btn.setTextSize(17);
                btn.setBackgroundResource(R.drawable.key_bg_special);
                setupBackspaceContinuousDelete(btn);
            } else if ("SHIFT".equals(key)) {
                btn.setText(isShift ? "⬆" : "⇧");
                btn.setTextSize(17);
                btn.setBackgroundResource(R.drawable.key_bg_special);
                btn.setOnClickListener(v -> {
                    isShift = !isShift;
                    renderKeyboard();
                });
            } else if ("#+=".equals(key)) {
                btn.setText("#+=");
                btn.setTextSize(15);
                btn.setBackgroundResource(R.drawable.key_bg_special);
                btn.setOnClickListener(v -> {
                    currentMode = Mode.SYMBOLS_2;
                    renderKeyboard();
                });
            } else if ("123".equals(key) && currentMode == Mode.SYMBOLS_2) {
                btn.setText("123");
                btn.setTextSize(15);
                btn.setBackgroundResource(R.drawable.key_bg_special);
                btn.setOnClickListener(v -> {
                    currentMode = Mode.SYMBOLS_1;
                    renderKeyboard();
                });
            } else {
                String displayKey = (currentMode == Mode.ENGLISH && isShift) ? key.toUpperCase() : key;
                btn.setText(displayKey);
                btn.setBackgroundResource(R.drawable.key_bg_normal);
                btn.setOnClickListener(v -> handleSymbol(displayKey));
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
        row.setPadding(0, dpToPx(2), 0, dpToPx(2));

        Button btn123 = createBottomKey(modeSwitchText, 1.3f, true);
        btn123.setOnClickListener(v -> {
            if ("123".equals(modeSwitchText)) {
                currentMode = Mode.SYMBOLS_1;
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

        String spaceText = (currentMode == Mode.BOPOMOFO) ? (composingCode.length() > 0 ? "注" : "空白") : "space";
        Button btnSpace = createBottomKey(spaceText, 4.3f, false);
        btnSpace.setOnClickListener(v -> handleSpace());

        Button btnEnter = createBottomKey("⏎", 1.4f, true);
        btnEnter.setOnClickListener(v -> {
            if (composingCode.length() > 0) {
                commitTextDirectly(composingCode.toString());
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

    private void setupBackspaceContinuousDelete(Button btn) {
        btn.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    deleteInterval = 100;
                    handleBackspace();
                    deleteHandler.postDelayed(deleteRunnable, 350);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    deleteHandler.removeCallbacks(deleteRunnable);
                    return true;
            }
            return false;
        });
    }

    private Button createBottomKey(String text, float weight, boolean special) {
        Button btn = new Button(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins(dpToPx(2), 0, dpToPx(2), 0);
        btn.setLayoutParams(lp);
        btn.setText(text);
        btn.setTextSize(15);
        btn.setTextColor(getColor(R.color.ios_text_color));
        btn.setBackgroundResource(special ? R.drawable.key_bg_special : R.drawable.key_bg_normal);
        return btn;
    }

    private void handleSymbol(String symbol) {
        if (currentMode == Mode.ENGLISH) {
            composingCode.append(symbol);
            updateEnglishCandidates();
            return;
        } else if (currentMode != Mode.BOPOMOFO) {
            commitTextDirectly(symbol);
            return;
        }

        composingCode.append(symbol);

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
            if (!candidatesList.isEmpty()) {
                onCandidateSelected(candidatesList.get(0));
            } else {
                commitTextDirectly(composingCode.toString());
            }
        } else {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.commitText(" ", 1);
        }
    }

    private void handleBackspace() {
        if (composingCode.length() > 0) {
            composingCode.deleteCharAt(composingCode.length() - 1);
            if (composingCode.length() == 0) {
                isPageB = false;
                renderKeyboard();
            }
            if (currentMode == Mode.ENGLISH) {
                updateEnglishCandidates();
            } else {
                updateCandidates();
            }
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

    private void updateEnglishCandidates() {
        candidatesList.clear();
        if (composingCode.length() > 0) {
            candidatesList.add(new BopomofoEngine.CandidateItem(composingCode.toString(), composingCode.length()));
            candidatesList.addAll(engine.getEnglishCandidates(composingCode.toString()));
        }
        candidateAdapter.notifyDataSetChanged();
        expandedCandidateAdapter.notifyDataSetChanged();
    }

    private void commitTextDirectly(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(text, 1);
        }
        clearComposing(false);
    }

    private void clearComposing() {
        clearComposing(false);
    }

    private void clearComposing(boolean isSelection) {
        composingCode.setLength(0);
        if (!isSelection) {
            candidatesList.clear();
        }
        candidateAdapter.notifyDataSetChanged();
        expandedCandidateAdapter.notifyDataSetChanged();

        if (isCandidateExpanded) toggleCandidateExpansion();

        if (isPageB) {
            isPageB = false;
            renderKeyboard();
        }
    }

    private void onCandidateSelected(BopomofoEngine.CandidateItem item) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(item.text, 1);
        }

        if (item.consumedLength > 0 && item.consumedLength < composingCode.length()) {
            // 連打：扣除已選取的注音字根，保留剩餘的注音繼續打
            composingCode.delete(0, item.consumedLength);
            updateCandidates();
            isPageB = false;
            renderKeyboard();
        } else {
            // 完整選字：載入關聯聯想詞庫供接續選擇
            composingCode.setLength(0);
            candidatesList.clear();
            if (currentMode == Mode.BOPOMOFO) {
                candidatesList.addAll(engine.getAssociationWords(item.text));
            }
            candidateAdapter.notifyDataSetChanged();
            expandedCandidateAdapter.notifyDataSetChanged();
            if (isPageB) {
                isPageB = false;
                renderKeyboard();
            }
        }
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }

    private static class CandidateAdapter extends RecyclerView.Adapter<CandidateAdapter.ViewHolder> {
        private final List<BopomofoEngine.CandidateItem> list;
        private final OnItemClick listener;

        interface OnItemClick {
            void onClick(BopomofoEngine.CandidateItem item);
        }

        CandidateAdapter(List<BopomofoEngine.CandidateItem> list, OnItemClick listener) {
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
            BopomofoEngine.CandidateItem item = list.get(position);
            holder.tv.setText(item.text);
            holder.itemView.setOnClickListener(v -> listener.onClick(item));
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
