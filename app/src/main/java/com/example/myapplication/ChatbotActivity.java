package com.example.myapplication;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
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

    // **IMPORTANT:** Replace with your actual Deepseek API Key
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

        // Initialize UI components
        messageEditText = findViewById(R.id.message_edit_text);
        sendButton = findViewById(R.id.send_button);
        chatRecyclerView = findViewById(R.id.chat_recycler_view);

        // Setup RecyclerView
        messageList = new ArrayList<>();
        chatAdapter = new ChatAdapter(messageList);
        chatRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        chatRecyclerView.setAdapter(chatAdapter);

        sendButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String messageText = messageEditText.getText().toString().trim();
                if (!messageText.isEmpty()) {
                    // 1. Add user message to UI
                    addToChat(messageText, Message.SENT_BY_USER);
                    messageEditText.setText(""); // Clear input

                    // 2. Call the Deepseek API
                    callDeepseekApi(messageText);
                }
            }
        });
    }

    /**
     * Helper to add a message to the RecyclerView and scroll to the bottom.
     */
    void addToChat(String message, String sentBy) {
        // Run on the UI thread since we are updating the view
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                messageList.add(new Message(message, sentBy));
                chatAdapter.notifyItemInserted(messageList.size() - 1);
                chatRecyclerView.scrollToPosition(messageList.size() - 1);
            }
        });
    }

    /**
     * Sends the user's message to the Deepseek Chat API.
     */
    void callDeepseekApi(String userMessage) {
        // Display a "Typing..." or placeholder message while waiting
        addToChat("Typing...", Message.SENT_BY_BOT);

        // 1. Build the JSON request body
        JSONObject jsonBody = new JSONObject();
        try {
            jsonBody.put("model", "deepseek-chat"); // Or another suitable Deepseek model

            JSONArray messagesArray = new JSONArray();
            JSONObject userMsg = new JSONObject();
            userMsg.put("role", "user");
            userMsg.put("content", userMessage);
            messagesArray.put(userMsg);

            jsonBody.put("messages", messagesArray);
            jsonBody.put("stream", false); // Request all content at once

        } catch (Exception e) {
            e.printStackTrace();
            return;
        }

        // 2. Build the OkHttp Request
        RequestBody requestBody = RequestBody.create(jsonBody.toString(), JSON);
        Request request = new Request.Builder()
                .url(DEEPSEEK_API_URL)
                .header("Authorization", "Bearer " + DEEPSEEK_API_KEY) // Authentication
                .post(requestBody)
                .build();

        // 3. Execute the request asynchronously
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // Remove the "Typing..." placeholder
                runOnUiThread(() -> messageList.remove(messageList.size() - 1));
                addToChat("Error: API request failed. Check internet/key.", Message.SENT_BY_BOT);
                e.printStackTrace();
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                // Remove the "Typing..." placeholder
                runOnUiThread(() -> messageList.remove(messageList.size() - 1));

                if (response.isSuccessful()) {
                    String responseBody = response.body().string();
                    try {
                        JSONObject jsonResponse = new JSONObject(responseBody);

                        // Extract the bot's message content
                        String botResponse = jsonResponse
                                .getJSONArray("choices")
                                .getJSONObject(0)
                                .getJSONObject("message")
                                .getString("content");

                        addToChat(botResponse, Message.SENT_BY_BOT);

                    } catch (Exception e) {
                        addToChat("Error: Could not parse Deepseek response.", Message.SENT_BY_BOT);
                        e.printStackTrace();
                    }
                } else {
                    addToChat("Error: Response code " + response.code(), Message.SENT_BY_BOT);
                }

                // Must close the response body
                response.close();
                runOnUiThread(() -> chatAdapter.notifyDataSetChanged());
            }
        });
    }
}