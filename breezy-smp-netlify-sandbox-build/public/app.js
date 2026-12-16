const products = [
  {id:"mc-starter",name:"Starter Mangcoins",desc:"A quick boost to get your journey moving.",price:0.99,category:"mangcoins",amount:"500 MC",icon:"◈",tone:"blue"},
  {id:"mc-silver",name:"Silver Mangcoins",desc:"More Mangcoins for your next upgrade.",price:1.99,category:"mangcoins",amount:"1,200 MC",icon:"✧",tone:"cyan"},
  {id:"mc-gold",name:"Gold Mangcoins",desc:"A solid stack for the shop.",price:3.99,category:"mangcoins",amount:"2,800 MC",icon:"◆",tone:"orange"},
  {id:"mc-diamond",name:"Diamond Mangcoins",desc:"A bigger balance for bigger plans.",price:6.99,category:"mangcoins",amount:"6,000 MC",icon:"💎",tone:"blue",tag:"POPULAR"},
  {id:"mc-mega",name:"Mega Mangcoins",desc:"The biggest Mangcoin package.",price:12.99,category:"mangcoins",amount:"13,000 MC",icon:"✦",tone:"purple",tag:"MEGA"},
  {id:"rank-breeze-perm",name:"Breeze Rank · Permanent",desc:"Permanent Breeze rank access.",price:4.99,category:"ranks",amount:"Permanent",icon:"☁",tone:"cyan"},
  {id:"rank-breeze-month",name:"Breeze Rank · 30 days",desc:"One-time 30-day pass. Renew manually.",price:2.99,category:"ranks",amount:"30 days",icon:"☁",tone:"cyan"},
  {id:"rank-gust-perm",name:"Gust Rank · Permanent",desc:"Permanent Gust rank access.",price:9.99,category:"ranks",amount:"Permanent",icon:"♜",tone:"purple"},
  {id:"rank-gust-month",name:"Gust Rank · 30 days",desc:"One-time 30-day pass. Renew manually.",price:5.99,category:"ranks",amount:"30 days",icon:"♜",tone:"purple"},
  {id:"rank-storm-perm",name:"Storm Rank · Permanent",desc:"Permanent Storm rank access.",price:19.99,category:"ranks",amount:"Permanent",icon:"⚡",tone:"orange",tag:"TOP RANK"},
  {id:"rank-storm-month",name:"Storm Rank · 30 days",desc:"One-time 30-day pass. Renew manually.",price:9.99,category:"ranks",amount:"30 days",icon:"⚡",tone:"orange"},
  {id:"crate-combat",name:"Combat Crate Key",desc:"Contents and drop percentages pending live loot-table verification. Temporarily unavailable.",price:2.99,category:"crates",amount:"1 key",icon:"▣",tone:"red",available:false},
  {id:"crate-elite",name:"Elite Crate Key",desc:"Contents and drop percentages pending live loot-table verification. Temporarily unavailable.",price:5.99,category:"crates",amount:"1 key",icon:"✧",tone:"purple",available:false},
  {id:"crate-breeze",name:"Breeze Crate Key",desc:"Contents and drop percentages pending live loot-table verification. Temporarily unavailable.",price:7.99,category:"crates",amount:"1 key",icon:"☁",tone:"cyan",available:false},
  {id:"bundle-combat",name:"Combat Bundle",desc:"3 Combat Keys + 1 Elite Key. Temporarily unavailable until crate odds are verified.",price:12.99,category:"bundles",amount:"4 keys",icon:"▣",tone:"red",tag:"BUNDLE",available:false},
  {id:"bundle-elite",name:"Elite Bundle",desc:"3 Elite Keys + 2 Breeze Keys. Temporarily unavailable until crate odds are verified.",price:24.99,category:"bundles",amount:"5 keys",icon:"✦",tone:"purple",tag:"POPULAR",available:false},
  {id:"bundle-ultimate",name:"Ultimate Bundle",desc:"5 Combat + 3 Elite + 2 Breeze Keys. Temporarily unavailable until crate odds are verified.",price:34.99,category:"bundles",amount:"10 keys",icon:"♛",tone:"orange",tag:"BEST VALUE",available:false}
];

let cart = [];
let activeCategory = "all";
let paypalSdkPromise = null;
let checkoutStarted = false;
const $ = selector => document.querySelector(selector);
const money = value => `$${Number(value).toFixed(2)}`;

function toast(message) {
  const el = $("#toast");
  if (!el) return;
  el.textContent = message;
  el.classList.add("show");
  window.clearTimeout(toast.timer);
  toast.timer = window.setTimeout(() => el.classList.remove("show"), 2400);
}

function showPage(page, updateHash = true) {
  const valid = ["home", "store", "ranks", "crates", "community"];
  const target = valid.includes(page) ? page : "home";
  document.querySelectorAll(".page").forEach(section => section.classList.toggle("active", section.dataset.page === target));
  document.querySelectorAll("[data-page-link]").forEach(link => {
    link.classList.toggle("active", link.dataset.pageLink === target && link.closest(".main-nav"));
  });
  $("#mainNav")?.classList.remove("open");
  closeCart();
  window.scrollTo({ top: 0, behavior: "instant" });
  if (updateHash && location.hash !== `#${target}`) history.pushState({ page: target }, "", `#${target}`);
}

function openCart() {
  $("#drawerBackdrop").classList.add("show");
  $("#cartDrawer").classList.add("open");
  $("#cartDrawer").setAttribute("aria-hidden", "false");
}
function closeCart() {
  $("#drawerBackdrop")?.classList.remove("show");
  $("#cartDrawer")?.classList.remove("open");
  $("#cartDrawer")?.setAttribute("aria-hidden", "true");
}

function renderProducts() {
  const query = $("#searchInput")?.value.trim().toLowerCase() || "";
  const list = products.filter(product => {
    const categoryMatch = activeCategory === "all" || product.category === activeCategory;
    const textMatch = `${product.name} ${product.desc} ${product.amount}`.toLowerCase().includes(query);
    return categoryMatch && textMatch;
  });
  $("#productGrid").innerHTML = list.length ? list.map(product => `
    <article class="product-card">
      <div class="product-art ${product.tone}">${product.tag ? `<span class="product-tag">${product.tag}</span>` : ""}<span>${product.icon}</span></div>
      <h3>${product.name}</h3><p>${product.desc}</p>
      <div class="product-bottom"><strong>${money(product.price)}</strong><button data-add="${product.id}" ${product.available === false ? "disabled title=\"Temporarily unavailable until crate contents and odds are confirmed\"" : ""}>${product.available === false ? "Coming soon" : "Add to cart +"}</button></div>
    </article>`).join("") : `<div class="no-results">No products match that search.</div>`;
}

function setCategory(category) {
  activeCategory = category;
  document.querySelectorAll("[data-category]").forEach(button => button.classList.toggle("active", button.dataset.category === category));
  renderProducts();
}

function addToCart(id) {
  const product = products.find(item => item.id === id);
  if (!product || product.available === false) return;
  cart.push(id);
  renderCart();
  toast(`${product.name} added to cart`);
}

function cartLines() {
  const counts = new Map();
  cart.forEach(id => counts.set(id, (counts.get(id) || 0) + 1));
  return [...counts.entries()].map(([id, quantity]) => ({ product: products.find(p => p.id === id), quantity })).filter(line => line.product);
}

function renderCart() {
  const lines = cartLines();
  $("#cartCount").textContent = cart.length;
  $("#cartItems").innerHTML = lines.length ? lines.map(({ product, quantity }) => `
    <div class="cart-line"><div><b>${product.name}</b><small>${product.amount} · Qty ${quantity}</small></div>
    <div class="cart-line-right"><b>${money(product.price * quantity)}</b><button data-remove="${product.id}">Remove</button></div></div>`).join("") : `<div class="empty-cart">Your cart is empty. Pick something from the store.</div>`;
  const total = lines.reduce((sum, line) => sum + line.product.price * line.quantity, 0);
  $("#cartSubtotal").textContent = money(total);
  $("#paypalButtonContainer").innerHTML = "";
  $("#checkoutBtn").hidden = false;
  $("#checkoutBtn").disabled = !lines.length;
  checkoutStarted = false;
  setCheckoutStatus("");
}

function setCheckoutStatus(message, kind = "") {
  const el = $("#checkoutStatus");
  el.textContent = message;
  el.className = `checkout-status ${kind}`;
}

async function loadPayPalSdk() {
  if (paypalSdkPromise) return paypalSdkPromise;
  paypalSdkPromise = (async () => {
    const response = await fetch("/api/paypal/config", { headers: { Accept: "application/json" } });
    const config = await response.json().catch(() => ({}));
    if (!response.ok || !config.clientId || config.environment !== "sandbox") {
      throw new Error(config.error || "PayPal Sandbox is not configured yet.");
    }
    if (!window.paypal) {
      await new Promise((resolve, reject) => {
        const script = document.createElement("script");
        script.src = `https://www.paypal.com/sdk/js?client-id=${encodeURIComponent(config.clientId)}&currency=${config.currency || "USD"}&intent=capture&components=buttons`;
        script.onload = resolve;
        script.onerror = () => reject(new Error("PayPal Sandbox checkout could not load. Check the connection and Sandbox Client ID."));
        document.head.appendChild(script);
      });
    }
    return window.paypal;
  })().catch(error => {
    paypalSdkPromise = null;
    throw error;
  });
  return paypalSdkPromise;
}

async function startCheckout() {
  if (checkoutStarted) return;
  if (!cart.length) return setCheckoutStatus("Your cart is empty.", "error");
  const username = $("#minecraftUsername").value.trim();
  if (!/^[A-Za-z0-9_]{3,16}$/.test(username)) {
    setCheckoutStatus("Enter a valid Minecraft Java username (3–16 letters, numbers or underscores).", "error");
    $("#minecraftUsername").focus();
    return;
  }
  checkoutStarted = true;
  $("#checkoutBtn").disabled = true;
  setCheckoutStatus("Loading secure PayPal Sandbox checkout…");
  try {
    const paypal = await loadPayPalSdk();
    $("#checkoutBtn").hidden = true;
    await paypal.Buttons({
      style: { layout: "vertical", color: "gold", shape: "rect", label: "paypal" },
      createOrder: async () => {
        const response = await fetch("/api/paypal/create-order", {
          method: "POST", headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ minecraftUsername: username, items: cartLines().map(({ product, quantity }) => ({ id: product.id, quantity })) })
        });
        const data = await response.json().catch(() => ({}));
        if (!response.ok || !data.id) throw new Error(data.error || "Could not create the Sandbox order.");
        return data.id;
      },
      onApprove: async data => {
        setCheckoutStatus("Approval received. Verifying the Sandbox capture with PayPal…");
        const response = await fetch("/api/paypal/capture-order", {
          method: "POST", headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ orderID: data.orderID })
        });
        const result = await response.json().catch(() => ({}));
        if (!response.ok || !result.ok) throw new Error(result.error || "Payment could not be verified.");
        cart = [];
        renderCart();
        setCheckoutStatus("Sandbox payment verified and recorded. No real money was charged; Minecraft delivery is not connected yet.", "success");
      },
      onCancel: () => setCheckoutStatus("Checkout cancelled. Your cart is still here."),
      onError: error => {
        console.error("PayPal checkout error", error);
        setCheckoutStatus(error?.message || "PayPal checkout failed. Please try again.", "error");
        // Restore the launch button so a closed popup or SDK error does not trap the cart.
        checkoutStarted = false;
        $("#checkoutBtn").hidden = false;
        $("#checkoutBtn").disabled = !cart.length;
        $("#paypalButtonContainer").innerHTML = "";
      }
    }).render("#paypalButtonContainer");
    setCheckoutStatus("Sandbox mode: test checkout only. No real money is charged.");
  } catch (error) {
    console.error("Checkout startup error", error);
    setCheckoutStatus(error?.message || "Checkout could not start. Refresh and try again.", "error");
    $("#checkoutBtn").hidden = false;
    $("#checkoutBtn").disabled = false;
    checkoutStarted = false;
  }
}

async function refreshServerStats() {
  try {
    const response = await fetch("/api/server/status", { headers: { Accept: "application/json" } });
    const data = await response.json();
    if (data.online === true) {
      const onlineText = data.maxPlayers ? `${data.playersOnline} / ${data.maxPlayers}` : String(data.playersOnline);
      $("#onlineCount").textContent = onlineText;
      $("#communityOnline").textContent = onlineText;
      $("#onlineSub").textContent = "Live server response";
      $("#communityOnlineSub").textContent = "Server is online";
      $("#serverState").textContent = "ONLINE";
      $("#serverVersion").textContent = data.version || "Java server";
      $("#headerOnline").textContent = `${data.playersOnline} online`;
      $("#headerStatusDot").classList.remove("offline");
    } else if (data.online === false) {
      $("#onlineCount").textContent = "0";
      $("#communityOnline").textContent = "0";
      $("#onlineSub").textContent = "No players online";
      $("#communityOnlineSub").textContent = "Server is offline";
      $("#serverState").textContent = "OFFLINE";
      $("#serverVersion").textContent = "breezysmp.net";
      $("#headerOnline").textContent = "Server offline";
      $("#headerStatusDot").classList.add("offline");
    } else {
      throw new Error("Status provider unavailable");
    }
  } catch (error) {
    $("#onlineCount").textContent = "—";
    $("#communityOnline").textContent = "—";
    $("#onlineSub").textContent = "Status temporarily unavailable";
    $("#communityOnlineSub").textContent = "Status temporarily unavailable";
    $("#serverState").textContent = "UNKNOWN";
    $("#headerOnline").textContent = "Status unavailable";
    $("#headerStatusDot").classList.add("offline");
  }
}

async function refreshRegisteredStats() {
  try {
    const response = await fetch("/api/server/registered-stats", { headers: { Accept: "application/json" } });
    const data = await response.json();
    if (Number.isSafeInteger(data.registeredPlayers)) {
      const formatted = data.registeredPlayers.toLocaleString("en-US");
      $("#registeredCount").textContent = formatted;
      $("#communityRegistered").textContent = formatted;
      const date = data.updatedAt ? new Date(data.updatedAt) : null;
      const label = date && !Number.isNaN(date.getTime()) ? `Updated ${date.toLocaleString()}` : "Server tracker connected";
      $("#registeredSub").textContent = label;
      $("#communityRegisteredSub").textContent = label;
    } else {
      $("#registeredCount").textContent = "—";
      $("#communityRegistered").textContent = "—";
      $("#registeredSub").textContent = "Install the Breezy stats plugin to connect";
      $("#communityRegisteredSub").textContent = "Server tracker not connected yet";
    }
  } catch {
    $("#registeredCount").textContent = "—";
    $("#communityRegistered").textContent = "—";
    $("#registeredSub").textContent = "Stats endpoint unavailable";
    $("#communityRegisteredSub").textContent = "Stats endpoint unavailable";
  }
}


async function refreshMoneyLeaderboard() {
  const list = $("#moneyLeaderboard");
  if (!list) return;
  try {
    const response = await fetch("/api/community/leaderboard", { headers: { Accept: "application/json" } });
    if (!response.ok) throw new Error("Leaderboard unavailable");
    const data = await response.json();
    list.replaceChildren();
    if (!Array.isArray(data.entries) || data.entries.length === 0) {
      const empty = document.createElement("li");
      empty.className = "leaderboard-empty";
      empty.textContent = "No Money balances have been recorded yet.";
      list.append(empty);
      return;
    }
    for (const entry of data.entries) {
      const row = document.createElement("li");
      row.className = "leaderboard-row";
      const rank = document.createElement("span");
      rank.className = "leaderboard-rank";
      rank.textContent = "#" + entry.rank;
      const name = document.createElement("a");
      name.className = "leaderboard-name";
      name.href = "/login.html?player=" + encodeURIComponent(entry.username);
      name.textContent = entry.username;
      const balance = document.createElement("strong");
      balance.className = "leaderboard-balance";
      balance.textContent = "$" + Number(entry.money).toFixed(2);
      row.append(rank, name, balance);
      list.append(row);
    }
  } catch {
    list.replaceChildren();
    const error = document.createElement("li");
    error.className = "leaderboard-empty";
    error.textContent = "Leaderboard is temporarily unavailable.";
    list.append(error);
  }
}

async function copyServerIp() {
  try {
    await navigator.clipboard.writeText("breezysmp.net");
    $("#copyFeedback").textContent = "Copied!";
    toast("Server IP copied: breezysmp.net");
  } catch {
    toast("Server IP: breezysmp.net");
  }
}

// One delegated listener handles navigation, products, cart and category changes.
document.addEventListener("click", event => {
  const pageLink = event.target.closest("[data-page-link]");
  if (pageLink) {
    event.preventDefault();
    showPage(pageLink.dataset.pageLink);
    return;
  }
  const add = event.target.closest("[data-add]");
  if (add) { addToCart(add.dataset.add); return; }
  const remove = event.target.closest("[data-remove]");
  if (remove) { cart = cart.filter(id => id !== remove.dataset.remove); renderCart(); return; }
  const category = event.target.closest("[data-category]");
  if (category) { setCategory(category.dataset.category); return; }
});

$("#cartOpen").addEventListener("click", openCart);
$("#cartClose").addEventListener("click", closeCart);
$("#drawerBackdrop").addEventListener("click", closeCart);
$("#checkoutBtn").addEventListener("click", startCheckout);
$("#searchInput").addEventListener("input", renderProducts);
$("#mobileMenu").addEventListener("click", () => $("#mainNav").classList.toggle("open"));
["#copyServerIp", "#copyServerIp2", "#copyServerIp3", "#copyServerIp4"].forEach(selector => $(selector)?.addEventListener("click", copyServerIp));
window.addEventListener("hashchange", () => showPage(location.hash.slice(1), false));
window.addEventListener("popstate", () => showPage(location.hash.slice(1), false));

renderProducts();
renderCart();
showPage(location.hash.slice(1) || "home", false);
refreshServerStats();
refreshRegisteredStats();
refreshMoneyLeaderboard();
window.setInterval(refreshServerStats, 60000);
window.setInterval(refreshRegisteredStats, 60000);
window.setInterval(refreshMoneyLeaderboard, 60000);
