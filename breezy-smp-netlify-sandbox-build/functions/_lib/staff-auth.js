export async function serverAuthorized(request, env) {
  const expected = env.BREEZY_STAFF_SYNC_TOKEN || "";
  const supplied = (request.headers.get("Authorization") || "").replace(/^Bearer\\s+/i, "");
  if (!expected || !supplied) return false;
  const encoder = new TextEncoder();
  const hashes = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(expected)),
    crypto.subtle.digest("SHA-256", encoder.encode(supplied))
  ]);
  const left = new Uint8Array(hashes[0]);
  const right = new Uint8Array(hashes[1]);
  let difference = left.length ^ right.length;
  const length = Math.max(left.length, right.length);
  for (let i = 0; i < length; i++) difference |= (left[i] || 0) ^ (right[i] || 0);
  return difference === 0;
}
