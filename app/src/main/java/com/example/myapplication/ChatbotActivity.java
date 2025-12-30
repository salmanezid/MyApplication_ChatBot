package com.example.myapplication;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class ChatbotActivity extends AppCompatActivity {

    private static final String DEEPSEEK_API_KEY = "sk-a3e20bc683ce48d8b73dc3dd4b42d614";
    private static final String DEEPSEEK_API_URL = "https://api.deepseek.com/v1/chat/completions";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private OkHttpClient client = new OkHttpClient();
    private List<Message> messageList;
    private ChatAdapter chatAdapter;
    private EditText messageEditText;
    private Button sendButton;
    private RecyclerView chatRecyclerView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chatbot);

        messageEditText = findViewById(R.id.message_edit_text);
        sendButton = findViewById(R.id.send_button);
        chatRecyclerView = findViewById(R.id.chat_recycler_view);

        messageList = new ArrayList<>();
        chatAdapter = new ChatAdapter(messageList);
        chatRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        chatRecyclerView.setAdapter(chatAdapter);

        sendButton.setOnClickListener(v -> {
            String messageText = messageEditText.getText().toString().trim();
            if (!messageText.isEmpty()) {
                addToChat(messageText, Message.SENT_BY_USER);
                messageEditText.setText("");
                callDeepseekApi(messageText);
            }
        });
    }

    // This method reads the text file you put in src/main/assets/app_info.txt
    private String getAppKnowledge() {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(getAssets().open("app_info.txt")))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
        } catch (IOException e) {
            // Fallback if the file is missing or cannot be read
            return "You are a helpful assistant for ArtisanConnect.";
        }
        return sb.toString();
    }

    void callDeepseekApi(String userMessage) {
        // Add "Typing..." placeholder on the UI thread
        runOnUiThread(() -> {
            messageList.add(new Message("Typing...", Message.SENT_BY_BOT));
            chatAdapter.notifyItemInserted(messageList.size() - 1);
            chatRecyclerView.scrollToPosition(messageList.size() - 1);
        });

        JSONObject jsonBody = new JSONObject();
        try {
            jsonBody.put("model", "deepseek-chat");

            JSONArray messagesArray = new JSONArray();

            // SYSTEM ROLE: Inject your PDF/Text content as context
            JSONObject systemMsg = new JSONObject();
            systemMsg.put("role", "system");
            systemMsg.put("content", "Use this app info to answer: " + getAppKnowledge());
            messagesArray.put(systemMsg);

            // USER ROLE: The user's question
            JSONObject userMsg = new JSONObject();
            userMsg.put("role", "user");
            userMsg.put("content", userMessage);
            messagesArray.put(userMsg);

            jsonBody.put("messages", messagesArray);
            jsonBody.put("stream", false);

        } catch (Exception e) {
            e.printStackTrace();
        }

        RequestBody requestBody = RequestBody.create(jsonBody.toString(), JSON);
        Request request = new Request.Builder()
                .url(DEEPSEEK_API_URL)
                .header("Authorization", "Bearer " + DEEPSEEK_API_KEY)
                .post(requestBody)
                .build();

        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                removeTypingAndAddResponse("Connection error. Please check internet.");
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (response.isSuccessful()) {
                    try {
                        String responseBody = response.body().string();
                        JSONObject jsonResponse = new JSONObject(responseBody);
                        String botResponse = jsonResponse.getJSONArray("choices")
                                .getJSONObject(0).getJSONObject("message").getString("content");
                        removeTypingAndAddResponse(botResponse);
                    } catch (Exception e) {
                        removeTypingAndAddResponse("Error parsing response.");
                    }
                } else {
                    removeTypingAndAddResponse("Server error. Code: " + response.code());
                }
                response.close();
            }
        });
    }

    // Helper to safely remove "Typing..." and add the bot's real answer
    private void removeTypingAndAddResponse(String responseText) {
        runOnUiThread(() -> {
            if (!messageList.isEmpty()) {
                int lastIndex = messageList.size() - 1;
                messageList.remove(lastIndex);
                chatAdapter.notifyItemRemoved(lastIndex);
            }
            addToChat(responseText, Message.SENT_BY_BOT);
        });
    }

    // The ONLY addToChat method in the class
    void addToChat(String message, String sentBy) {
        runOnUiThread(() -> {
            messageList.add(new Message(message, sentBy));
            chatAdapter.notifyItemInserted(messageList.size() - 1);
            chatRecyclerView.scrollToPosition(messageList.size() - 1);
        });
    }
}