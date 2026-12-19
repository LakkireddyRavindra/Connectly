import { Camera, X } from "lucide-react";
import { useRef, useState } from "react";
import { api, problem } from "./api";
import { Avatar, Notice } from "./ui";

async function thumbnail(file) {
  if (!["image/jpeg", "image/png", "image/webp"].includes(file.type) || file.size > 10 * 1024 ** 2)
    throw Error("Choose a JPG, PNG or WebP image up to 10 MB.");
  const bitmap = await createImageBitmap(file);
  try {
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = 192;
    const ctx = canvas.getContext("2d");
    const side = Math.min(bitmap.width, bitmap.height);
    ctx.fillStyle = "white";
    ctx.fillRect(0, 0, 192, 192);
    ctx.drawImage(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2,
      side, side, 0, 0, 192, 192);
    return canvas.toDataURL("image/jpeg", 0.82);
  } finally {
    bitmap.close();
  }
}

export default function Profile({ user, onSave }) {
  const [bio, setBio] = useState("");
  const dialog = useRef(null);
  const [image, setImage] = useState(user.profileImage);
  const [error, fail] = useState("");
  const [busy, setBusy] = useState(false);

  function open() {
    setBio(user.bio || "");
    dialog.current.querySelector("form").reset();
    setImage(user.profileImage);
    fail("");
    dialog.current.showModal();
  }

  async function choose(event) {
    const file = event.target.files[0];
    if (!file) return;
    event.target.value = "";
    setBusy(true);
    fail("");
    try {
      setImage(await thumbnail(file));
    } catch (e) {
      fail(e.message || "Could not read this photo.");
    } finally {
      setBusy(false);
    }
  }

  async function submit(event) {
    event.preventDefault();
    const fields = Object.fromEntries(new FormData(event.currentTarget));
    if (!fields.displayName.trim()) return fail("Enter a display name.");
    setBusy(true);
    try {
      const { data } = await api.put("/users/me", { ...fields, profileImage: image });
      onSave(data);
      dialog.current?.close();
    } catch (e) {
      fail(problem(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <button className="self" title="Edit profile" aria-label="Edit profile" onClick={open}>
        <Avatar person={user} />
      </button>
      <dialog ref={dialog} className="nickname-dialog profile-editor" aria-labelledby="profile-heading"
        onCancel={(event) => busy && event.preventDefault()}>
        <form onSubmit={submit}>
          <div className="panel-heading">
            <h2 id="profile-heading">Edit profile</h2>
            <button className="panel-close" type="button" disabled={busy} aria-label="Close"
              onClick={() => dialog.current.close()}><X size={17} /></button>
          </div>
          <fieldset disabled={busy}>
            <div className="photo-strip">
              <Avatar person={{ ...user, profileImage: image }} />
              <label className="btn btn-light">
                <Camera size={16} /> {image ? "Change photo" : "Choose photo"}
                <input className="visually-hidden" type="file" accept="image/jpeg,image/png,image/webp" onChange={choose} />
              </label>
              {image && <button type="button" className="remove-photo" onClick={() => setImage(null)}>Remove</button>}
            </div>
            <label>Username <span className="field-hint">for sign-in and search</span>
              <input className="form-control" name="username" defaultValue={user.username}
                required pattern="[a-z0-9_]{3,30}" maxLength={30} />
            </label>
            <small>3–30 lowercase letters, numbers or underscores.</small>
            <label>Display name <span className="field-hint">shown in chats</span>
              <input className="form-control" placeholder="e.g. Ravi Reddy" name="displayName" defaultValue={user.displayName} required maxLength={100} />
            </label>
            <label>Bio <span className="field-hint float-end">{bio.length}/500</span>
              <textarea className="form-control" name="bio" placeholder="e.g. Java developer who loves hiking" value={bio} onChange={e => setBio(e.target.value)} maxLength={500} rows={2} />
            </label>
            <small>Visible to others on your profile.</small>
            <Notice error={error} />
            <div className="panel-actions">
              <button type="button" className="btn btn-light" onClick={() => dialog.current.close()}>Cancel</button>
              <button className="btn btn-primary">{busy ? "Working…" : "Save changes"}</button>
            </div>
          </fieldset>
        </form>
      </dialog>
    </>
  );
}
