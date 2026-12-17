import { useEffect, useRef, useState } from "react";
import { Paperclip, Play, X } from "lucide-react";
import { api, problem } from "./api";

export function Attachment({ item }) {
  const video = item.messageType === "VIDEO";
  const [load, setLoad] = useState(!video),
    [url, setUrl] = useState(""),
    [error, fail] = useState(false);
  useEffect(() => {
    if (!load) return;
    const controller = new AbortController();
    let blobUrl;
    api
      .get("/media/" + item.mediaId, {
        responseType: "blob",
        timeout: 120000,
        signal: controller.signal,
      })
      .then(({ data }) => {
        if (controller.signal.aborted) return;
        blobUrl = URL.createObjectURL(data);
        setUrl(blobUrl);
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          fail(true);
          setLoad(false);
        }
      });
    return () => {
      controller.abort();
      if (blobUrl) URL.revokeObjectURL(blobUrl);
    };
  }, [load, item.mediaId]);
  if (!load)
    return (
      <button
        className="media-load"
        onClick={() => {
          setLoad(true);
          fail(false);
        }}
      >
        <Play size={18} />
        {error ? "Retry attachment" : "Load video"}
      </button>
    );
  if (!url) return <span role="status">Loading attachment…</span>;
  return video ? (
    <video controls playsInline src={url} />
  ) : (
    <img
      src={url}
      alt="Shared photo"
      onError={() => {
        fail(true);
        setLoad(false);
      }}
    />
  );
}
export function Upload({ id, onSent, onError }) {
  const file = useRef(),
    ctrl = useRef();
  const [progress, setProgress] = useState(null);
  useEffect(() => () => ctrl.current?.abort(), []);
  async function send(event) {
    const selected = event.target.files?.[0];
    if (!selected) return;
    event.target.value = "";
    const form = new FormData();
    form.append("file", selected);
    form.append("conversationId", id);
    const request = new AbortController();
    ctrl.current = request;
    setProgress(0);
    onError("");
    try {
      const { data } = await api.post("/media/upload", form, {
        signal: request.signal,
        timeout: 180000,
        onUploadProgress: (e) => {
          if (e.total && !request.signal.aborted)
            setProgress(Math.round((100 * e.loaded) / e.total));
        },
      });
      onSent({
        conversationId: id,
        id: data.messageId,
        mediaId: data.id,
        messageType: data.contentType.startsWith("image/") ? "IMAGE" : "VIDEO",
        createdAt: data.createdAt,
        expiresAt: data.expiresAt,
        status: "SENT",
      });
    } catch (e) {
      if (!request.signal.aborted) onError(problem(e));
    } finally {
      setProgress(null);
      ctrl.current = null;
    }
  }
  return (
    <>
      <input
        hidden
        ref={file}
        type="file"
        accept="image/jpeg,image/png,image/webp,image/gif,video/mp4,video/webm"
        onChange={send}
      />
      <button
        type="button"
        title="Send photo or video"
        aria-label="Send photo or video"
        className="icon"
        disabled={progress !== null}
        onClick={() => file.current.click()}
      >
        <Paperclip />
      </button>
      {progress !== null && (
        <div className="upload" role="status">
          <progress max="100" value={progress} />
          {progress === 100 ? "Sending…" : progress + "%"}
          <button
            type="button"
            className="icon"
            aria-label="Cancel upload"
            onClick={() => ctrl.current?.abort()}
          >
            <X />
          </button>
        </div>
      )}
    </>
  );
}
