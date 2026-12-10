import shrinkImage from './shrinkImage';

const bigFile = (type) => new File([new Uint8Array(500 * 1024)], 'photo', { type });

function mockBrowser({ alpha }) {
    global.createImageBitmap = jest.fn().mockResolvedValue({ width: 4000, height: 3000 });
    const canvas = {
        getContext: () => ({
            drawImage: jest.fn(),
            getImageData: () => ({ data: [0, 0, 0, alpha] }),
        }),
        toBlob: (resolve, type) => resolve(new Blob(['x'], { type })),
    };
    const realCreate = document.createElement.bind(document);
    jest.spyOn(document, 'createElement').mockImplementation((tag) => (tag === 'canvas' ? canvas : realCreate(tag)));
    return canvas;
}

afterEach(() => {
    jest.restoreAllMocks();
    delete global.createImageBitmap;
});

test('a big opaque PNG becomes a JPEG no wider than 1200px', async () => {
    const canvas = mockBrowser({ alpha: 255 });
    const result = await shrinkImage(bigFile('image/png'));
    expect(result.type).toBe('image/jpeg');
    expect(canvas.width).toBe(1200);
    expect(canvas.height).toBe(900);
});

test('a PNG with transparent parts stays PNG', async () => {
    mockBrowser({ alpha: 0 });
    const result = await shrinkImage(bigFile('image/png'));
    expect(result.type).toBe('image/png');
});

test('a small file is sent unchanged', async () => {
    const file = new File(['x'], 'small.jpg', { type: 'image/jpeg' });
    expect(await shrinkImage(file)).toBe(file);
});
