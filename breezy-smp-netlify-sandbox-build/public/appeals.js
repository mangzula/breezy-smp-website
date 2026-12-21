const $ = selector => document.querySelector(selector);
const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, char => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
}[char]));
const formatTime = seconds => seconds ? new Date(Number(seconds) * 1000).toLocaleString() : "Unknown";

async function loadAppeals() {
  const status = $("#accountStatus");
  try {
    const meResponse = await fetch("/api/auth/me", { headers: { Accept: "application/json" } });
    const me = await meResponse.json().catch(() => ({}));
    if (!meResponse.ok || !me.loggedIn) {
      status.className = "portal-status error";
      status.innerHTML = 'Sign in with your linked Minecraft account to submit or view appeals. <a href="/login.html">Open account login ↗</a>';
      $("#appealHistory").textContent = "Log in to view your private appeal history.";
      return;
    }
    status.className = "portal-status success";
    status.textContent = "Signed in as " + me.username + ". Appeals are tied to this Minecraft UUID.";
    const response = await fetch("/api/appeals", { headers: { Accept: "application/json" } });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(data.error || "Could not load appeals.");
    const panel = $("#activeBanPanel");
    panel.hidden = !data.activeBan;
    if (data.activeBan) {
      $("#activeBanDetails").innerHTML =
        "<p><b>Reason:</b> " + escapeHtml(data.activeBan.reason) + "</p>" +
        "<p><b>Issued:</b> " + escapeHtml(formatTime(data.activeBan.issued_at)) + "</p>" +
        "<p><b>Expires:</b> " + (Number(data.activeBan.expires_at) === 0 ? "Permanent" : escapeHtml(formatTime(data.activeBan.expires_at))) + "</p>";
      const eligibility = $("#appealEligibility");
      if (data.canAppeal) {
        eligibility.className = "portal-status success";
        eligibility.textContent = "You can submit an appeal for this ban.";
        $("#appealForm").hidden = false;
      } else {
        eligibility.className = "portal-status";
        eligibility.textContent = data.retryAt
          ? "Your last appeal was denied. You can submit another after " + formatTime(data.retryAt) + "."
          : "An appeal for this ban is already being reviewed or has been approved.";
        $("#appealForm").hidden = true;
      }
    } else {
      $("#appealHistory").insertAdjacentHTML("beforebegin", "");
    }
    const history = data.appeals || [];
    $("#appealHistory").innerHTML = history.length ? history.map(appeal =>
      '<article class="appeal-row"><strong>Appeal #' + escapeHtml(appeal.id) + ' — ' + escapeHtml(appeal.status) + '</strong>' +
      '<div class="appeal-meta">Submitted ' + escapeHtml(formatTime(appeal.submitted_at)) +
      (appeal.reviewed_at ? ' · Reviewed ' + escapeHtml(formatTime(appeal.reviewed_at)) : '') + '</div>' +
      '<p>' + escapeHtml(appeal.reason) + '</p>' +
      (appeal.staff_note ? '<p><b>Staff response:</b> ' + escapeHtml(appeal.staff_note) + '</p>' : '') +
      '</article>'
    ).join("") : "No appeals have been submitted from this account.";
  } catch (error) {
    status.className = "portal-status error";
    status.textContent = error.message || "Something went wrong.";
  }
}

$("#appealForm").addEventListener("submit", async event => {
  event.preventDefault();
  const button = $("#submitAppeal");
  const eligibility = $("#appealEligibility");
  button.disabled = true;
  try {
    const response = await fetch("/api/appeals", {
      method: "POST",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify({ reason: $("#appealReason").value })
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(data.error || "Could not submit your appeal.");
    eligibility.className = "portal-status success";
    eligibility.textContent = "Appeal submitted. Staff can now review it from the private dashboard.";
    $("#appealReason").value = "";
    $("#appealForm").hidden = true;
    await loadAppeals();
  } catch (error) {
    eligibility.className = "portal-status error";
    eligibility.textContent = error.message;
  } finally {
    button.disabled = false;
  }
});

loadAppeals();
