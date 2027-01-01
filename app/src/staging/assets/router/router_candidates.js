(function pendingModel(doc) {
    // Negative hints only. These exact title fixtures are synthetic, not vendor
    // selectors. Never inspect form fields, client lists or the page body.
    const title = doc.title;
    if (typeof title !== 'string' || title.length > 96) return null;
    const label = title.trim().replace(/\s+/g,' ').toUpperCase();
    // Evidence scopes: tests/virtual/README.md and brasil.md. A menu or guide
    // never grants LOGIN, INVENTORY or a command. No IP-based selection.
    const candidates = [
        ['TP-LINK','ARCHER C6', 'MODEL'],
        ['TP-LINK','ARCHER C6 V4', 'MODEL'],
        ['TP-LINK','ARCHER C6 V4 221212 ROUTER', 'EMULATED_MENU'],
        ['TP-LINK','ARCHER C6 V4 AP', 'EMULATED_AP'],
        ['HUAWEI','AX2S', 'SCHEDULE_GUIDE'],
        ['INTELBRAS','W5-1200F', 'MODEL_GUIDE'],
        ['HUAWEI','HG8245Q2', 'INVENTORY_GUIDE'],
        ['SAGEMCOM','F-ST 3486', 'INVENTORY_GUIDE'],
        ['ZTE','ZXHN F6645', 'INVENTORY_GUIDE']
    ];
    for (const [brand,model,source] of candidates) {
        if (label === model || label === brand+' '+model) return source;
    }
    return null;
})
