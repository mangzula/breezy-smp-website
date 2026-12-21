const $ = selector => document.querySelector(selector);
const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, char => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
}[char]));
const formatTime = value => {
  if (!value) return "Unknown time";
  const date = typeof value === "number" ? new Date(value * 1000) : new Date(value);
  return Number.isNaN(date.getTime()) ? "Unknown time" : date.toLocaleString();
};
const status = $("#staffStatus");
let appeals = [];
let reports = [];

async function api(path, options = {}) {
  const response = await fetch(path, { headers: { Accept: "application/json", ...(options.headers || {}) }, ...options });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.error || "Request failed.");
  return data;
}

function showTab(name) {
  document.querySelectorAll("[data-tab]").forEach(button => button.classList.toggle("active", button.dataset.tab === name));
  document.querySelectorAll("[data-panel]").forEach(panel => { panel.hidden = panel.dataset.panel !== name; });
}
document.querySelectorAll("[data-tab]").forEach(button => button.addEventListener("click", () => showTab(button.dataset.tab)));

async function loadAppeals() {
  try {
    const data = await api("/api/staff/appeals");
    appeals = data.appeals || [];
    status.textContent = "Signed in as " + data.staff.username + " · " + data.staff.role + ".";
    $("#appealsList").innerHTML = appeals.length ? appeals.map(item =>
      '<article class="staff-item"><h3>Appeal #' + escapeHtml(item.id) + ' · ' + escapeHtml(item.status) + '</h3>' +
      '<div class="staff-meta">' + escapeHtml(item.player_username) + ' · ' + escapeHtml(formatTime(item.submitted_at)) + '</div>' +
      '<p><b>Ban:</b> ' + escapeHtml(item.ban_reason || "Ban record unavailable") + '<br><b>Appeal:</b> ' + escapeHtml(item.reason) + '</p>' +
      (item.staff_note ? '<p><b>Previous staff note:</b> ' + escapeHtml(item.staff_note) + '</p>' : '') +
      (item.status === "OPEN" ? '<textarea class="staff-note" id="appeal-note-' + escapeHtml(item.id) + '" maxlength="500" placeholder="Staff note (optional)"></textarea>' +
      '<div class="staff-actions"><button class="approve" data-appeal="' + escapeHtml(item.id) + '" data-decision="APPROVED">Approve & unban</button>' +
      '<button class="deny" data-appeal="' + escapeHtml(item.id) + '" data-decision="DENIED">Deny appeal</button></div>' : '') +
      '</article>'
    ).join("") : '<div class="staff-empty">No appeals have been submitted.</div>';
  } catch (error) {
    $("#appealsList").textContent = error.message;
  }
}

let currentStaffUuid = "";

async function loadReports() {
  try {
    const data = await api("/api/staff/reports");
    reports = data.reports || [];
    currentStaffUuid = data.staff?.uuid || currentStaffUuid;
    if (data.staff && !status.textContent.includes(data.staff.username)) {
      status.textContent = "Signed in as " + data.staff.username + " · " + data.staff.role + ".";
    }
    $("#reportsList").innerHTML = reports.length ? reports.map(item => {
      const evidence = item.evidence || {};
      const targetLocation = evidence.targetLocation || {};
      const reporterLocation = evidence.reporterLocation || {};
      const chat = Array.isArray(evidence.recentPublicChat) ? evidence.recentPublicChat : [];
      const assignedToMe = item.assigned_to_uuid && item.assigned_to_uuid === currentStaffUuid;
      const assignedLabel = item.assigned_to_username
        ? "Assigned to " + item.assigned_to_username
        : "Not assigned";
      let controls = "";
      if (item.status === "OPEN") {
        controls = '<div class="staff-actions"><button class="approve" data-report-action="ASSIGN" data-report="' + escapeHtml(item.report_id) + '">Assign to me</button></div>';
      } else if (item.status === "IN_PROGRESS" && assignedToMe) {
        controls = '<textarea class="staff-note" id="report-note-' + escapeHtml(item.report_id) + '" maxlength="1000" placeholder="Investigation notes (add what you checked)"></textarea>' +
          '<div class="staff-actions"><button data-report-action="INVESTIGATE" data-report="' + escapeHtml(item.report_id) + '">Save investigation note</button></div>' +
          '<textarea class="staff-note" id="report-resolution-' + escapeHtml(item.report_id) + '" maxlength="500" placeholder="Final resolution"></textarea>' +
          '<div class="staff-actions"><button class="close-report" data-report-action="CLOSE" data-report="' + escapeHtml(item.report_id) + '">Resolve report</button></div>';
      }
      return '<article class="staff-item"><h3>Report #' + escapeHtml(item.report_id) + ' · ' + escapeHtml(item.status) + '</h3>' +
        '<div class="staff-meta">' + escapeHtml(item.reporter_username) + ' reported ' + escapeHtml(item.target_username) + ' · ' + escapeHtml(formatTime(item.created_at)) + '</div>' +
        '<p><b>Assigned:</b> ' + escapeHtml(assignedLabel) + '</p>' +
        '<p><b>Reason:</b> ' + escapeHtml(item.reason) + '</p>' +
        '<p><b>Target location:</b> ' + escapeHtml(targetLocation.world || "Not available") +
        (targetLocation.world ? ' ' + escapeHtml(targetLocation.x) + ', ' + escapeHtml(targetLocation.y) + ', ' + escapeHtml(targetLocation.z) : '') +
        '<br><b>Reporter location:</b> ' + escapeHtml(reporterLocation.world || "Not available") +
        (reporterLocation.world ? ' ' + escapeHtml(reporterLocation.x) + ', ' + escapeHtml(reporterLocation.y) + ', ' + escapeHtml(reporterLocation.z) : '') + '</p>' +
        (chat.length ? '<p><b>Recent public chat:</b><br>' + chat.map(line => escapeHtml(line)).join("<br>") + '</p>' : '<p>No recent public chat evidence was captured. Private messages are not collected.</p>') +
        (item.investigation_note ? '<p><b>Investigation notes:</b><br>' + escapeHtml(item.investigation_note) + '</p>' : '') +
        (item.status === "CLOSED" ? '<p><b>Resolution:</b> ' + escapeHtml(item.resolution || "Reviewed") + '</p>' : controls) +
        '</article>';
    }).join("") : '<div class="staff-empty">No reports have been submitted.</div>';
  } catch (error) {
    $("#reportsList").textContent = error.message;
  }
}

async function loadAudit() {
  try {
    const data = await api("/api/staff/audit");
    $("#auditTab").hidden = false;
    $("#auditList").innerHTML = (data.entries || []).length ? data.entries.map(item =>
      '<article class="staff-item"><h3>' + escapeHtml(item.action) + ' · ' + escapeHtml(item.target) + '</h3>' +
      '<div class="staff-meta">' + escapeHtml(formatTime(item.created_at)) + ' · ' + escapeHtml(item.actor) + ' · ' + escapeHtml(item.source) + '</div>' +
      '<p>' + escapeHtml(item.details) + '</p></article>'
    ).join("") : '<div class="staff-empty">No audit entries.</div>';
  } catch (error) {
    $("#auditList").textContent = error.message;
  }
}

document.addEventListener("click", async event => {
  const appealButton = event.target.closest("[data-appeal]");
  if (appealButton) {
    appealButton.disabled = true;
    const id = Number(appealButton.dataset.appeal);
    const note = $("#appeal-note-" + id)?.value || "";
    try {
      await api("/api/staff/appeals", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ appealId: id, decision: appealButton.dataset.decision, note })
      });
      await loadAppeals();
    } catch (error) {
      status.textContent = error.message;
      appealButton.disabled = false;
    }
    return;
  }
  const storeButton = event.target.closest("[data-store-delivery]");
  if (storeButton) {
    storeButton.disabled = true;
    const deliveryId = storeButton.dataset.storeDelivery;
    const note = $("#store-note-" + CSS.escape(deliveryId))?.value || "";
    try {
      await api("/api/staff/store-deliveries", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ deliveryId, note })
      });
      await Promise.all([loadStoreReviews(), loadAudit()]);
    } catch (error) {
      status.textContent = error.message;
      storeButton.disabled = false;
    }
    return;
  }
  const reportButton = event.target.closest("[data-report]");
  if (reportButton) {
    reportButton.disabled = true;
    const id = Number(reportButton.dataset.report);
    const action = reportButton.dataset.reportAction;
    const note = $("#report-note-" + id)?.value || "";
    const resolution = $("#report-resolution-" + id)?.value || "";
    try {
      await api("/api/staff/reports", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ reportId: id, action, note, resolution })
      });
      await loadReports();
    } catch (error) {
      status.textContent = error.message;
      reportButton.disabled = false;
    }
  }
});

async function init() {
  try {
    const me = await api("/api/auth/me");
    if (!me.loggedIn) throw new Error("Sign in with your linked Minecraft account to continue.");
    await Promise.all([loadAppeals(), loadReports(), loadAudit(), loadStoreReviews()]);
  } catch (error) {
    status.textContent = error.message + " Open the account page to sign in.";
  }
}
init();
