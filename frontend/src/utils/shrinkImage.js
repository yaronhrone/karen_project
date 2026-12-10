// Product photos are shrunk in the browser before upload: longest side up to
// MAX_SIDE px, re-encoded as JPEG. A picture with transparent parts stays PNG,
// because JPEG would paint them black. The server rejects files over 10MB.
// If anything goes wrong (the browser cannot decode the file, no canvas) the
// original file is sent unchanged.
const MAX_SIDE = 1200;
const QUALITY = 0.82;
// Smaller than this is already fine - keep the original bytes untouched.
const SKIP_BELOW_BYTES = 300 * 1024;

function hasTransparency(context, width, height) {
    const { data } = context.getImageData(0, 0, width, height);
    for (let i = 3; i < data.length; i += 4) {
        if (data[i] < 255) return true;
    }
    return false;
}

export default async function shrinkImage(file) {
    try {
        if (!file || file.size < SKIP_BELOW_BYTES || typeof createImageBitmap !== 'function') {
            return file;
        }
        const bitmap = await createImageBitmap(file);
        const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
        const canvas = document.createElement('canvas');
        canvas.width = Math.round(bitmap.width * scale);
        canvas.height = Math.round(bitmap.height * scale);
        const context = canvas.getContext('2d');
        context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
        if (bitmap.close) bitmap.close();
        const keepPng = file.type !== 'image/jpeg' && hasTransparency(context, canvas.width, canvas.height);
        const type = keepPng ? 'image/png' : 'image/jpeg';
        const blob = await new Promise((resolve) => canvas.toBlob(resolve, type, QUALITY));
        if (!blob || blob.size >= file.size) return file;
        return new File([blob], keepPng ? 'upload.png' : 'upload.jpg', { type });
    } catch (e) {
        return file;
    }
}
