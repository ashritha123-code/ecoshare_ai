package com.ecoshare.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ecoshare.ai.data.model.DonationRequestDto

@Composable
fun RequestsScreen(
    requests: List<DonationRequestDto>,
    currentUserId: String,
    loading: Boolean,
    onRefresh: () -> Unit,
    onUpdateStatus: (requestId: String, newStatus: String, pickupInstructions: String?) -> Unit,
    onOpenChat: (DonationRequestDto) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var approveTarget by remember { mutableStateOf<DonationRequestDto?>(null) }

    val incomingApprovals = remember(requests, currentUserId) {
        requests.filter { it.donorId == currentUserId }
    }
    val myRequests = remember(requests, currentUserId) {
        requests.filter { it.receiverId == currentUserId }
    }
    val visibleList = if (selectedTab == 0) myRequests else incomingApprovals

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Requests & Approvals",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Requests")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
            ) {
                Text("My Requests (${myRequests.size})")
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
            ) {
                Text("Donor Approvals (${incomingApprovals.size})")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (loading && visibleList.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (visibleList.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (selectedTab == 0) {
                        "You haven't requested any items yet."
                    } else {
                        "No incoming requests for your donations yet."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(visibleList, key = { it.id }) { req ->
                    RequestCard(
                        request = req,
                        isDonorView = selectedTab == 1,
                        onApproveClick = { approveTarget = req },
                        onRejectClick = { onUpdateStatus(req.id, "rejected", null) },
                        onCompleteClick = { onUpdateStatus(req.id, "completed", null) },
                        onOpenChat = { onOpenChat(req) }
                    )
                }
            }
        }
    }

    approveTarget?.let { req ->
        var instructions by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { approveTarget = null },
            title = { Text("Approve \"${req.donationTitle}\"") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Requester: ${req.receiverName}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = instructions,
                        onValueChange = { instructions = it },
                        label = { Text("Pickup instructions (optional)") },
                        placeholder = { Text("e.g., Gate 2, call when outside") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateStatus(req.id, "accepted", instructions.takeIf { it.isNotBlank() })
                    approveTarget = null
                }) {
                    Text("Accept & Unlock Chat")
                }
            },
            dismissButton = {
                TextButton(onClick = { approveTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun RequestCard(
    request: DonationRequestDto,
    isDonorView: Boolean,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit,
    onCompleteClick: () -> Unit,
    onOpenChat: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = request.donationTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                AssistChip(
                    onClick = {},
                    label = { Text(request.status.replaceFirstChar { it.uppercase() }) }
                )
            }

            Text(
                text = if (isDonorView) "Requested by: ${request.receiverName}" else "Donor: ${request.donorName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            request.note?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = "Note: \"$note\"",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            request.pickupInstructions?.takeIf { it.isNotBlank() }?.let { instr ->
                Text(
                    text = "Pickup: $instr",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isDonorView && request.status == "pending") {
                    Button(onClick = onApproveClick, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Accept")
                    }
                    OutlinedButton(onClick = onRejectClick, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reject")
                    }
                }

                if (request.status == "accepted") {
                    Button(onClick = onOpenChat, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Chat & Map")
                    }
                    OutlinedButton(onClick = onCompleteClick, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Completed")
                    }
                } else if (request.status == "completed") {
                    OutlinedButton(onClick = onOpenChat, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("View Chat History")
                    }
                }
            }
        }
    }
}
